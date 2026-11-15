package mchorse.bbs_mod.utils.keyframes.texture;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.resources.Pixels;

public final class TextureTweenPbr
{
    private static final int DEFAULT_NORMAL_RGBA = (128 << 24) | (128 << 16) | (255 << 8) | 255;
    private static final int DEFAULT_SPECULAR_RGBA = 0x00000000;

    private TextureTweenPbr()
    {}

    public static Link companionLink(Link baseLink, String suffix)
    {
        if (baseLink == null || baseLink.path == null)
        {
            return null;
        }

        int dot = baseLink.path.lastIndexOf('.');

        if (dot <= 0)
        {
            return null;
        }

        String path = baseLink.path.substring(0, dot) + suffix + baseLink.path.substring(dot);

        return new Link(baseLink.source, path);
    }

    public static void blendNormal(
        Pixels normalA,
        Pixels normalB,
        Pixels albedoResult,
        Pixels destination,
        float progress,
        TextureTweenSettings settings,
        int seed,
        TextureCoordinates coordinates
    )
    {
        float clampedProgress = clamp01(progress);
        int mode = settings.getMode();

        for (int y = 0; y < destination.height; y++)
        {
            for (int x = 0; x < destination.width; x++)
            {
                int albedoAlpha = albedoResult.getRgba(x, y) & 0xFF;

                if (albedoAlpha <= 0)
                {
                    destination.setRgba(x, y, 0x00000000);
                    continue;
                }

                int rgbaA = normalA != null
                    ? TextureTweenBlender.sampleNearest(normalA, x, y, destination.width, destination.height)
                    : DEFAULT_NORMAL_RGBA;
                int rgbaB = normalB != null
                    ? TextureTweenBlender.sampleNearest(normalB, x, y, destination.width, destination.height)
                    : DEFAULT_NORMAL_RGBA;
                float weightB = computeChannelWeight(x, y, destination.width, destination.height, clampedProgress, mode, settings, seed, coordinates);

                destination.setRgba(x, y, interpolateNormalPixel(rgbaA, rgbaB, weightB, albedoAlpha));
            }
        }
    }

    public static void blendSpecular(
        Pixels specularA,
        Pixels specularB,
        Pixels albedoA,
        Pixels albedoB,
        Pixels albedoResult,
        Pixels destination,
        float progress,
        TextureTweenSettings settings,
        int seed,
        TextureCoordinates coordinates
    )
    {
        float clampedProgress = clamp01(progress);
        int mode = settings.getMode();
        boolean pbrGlow = settings.isPbrGlow();
        float glowStrength = settings.getPbrGlowStrength();

        for (int y = 0; y < destination.height; y++)
        {
            for (int x = 0; x < destination.width; x++)
            {
                int outAlbedo = albedoResult.getRgba(x, y);
                int albedoAlpha = outAlbedo & 0xFF;

                if (albedoAlpha <= 0)
                {
                    destination.setRgba(x, y, 0x00000000);
                    continue;
                }

                int specRgbaA = specularA != null
                    ? TextureTweenBlender.sampleNearest(specularA, x, y, destination.width, destination.height)
                    : DEFAULT_SPECULAR_RGBA;
                int specRgbaB = specularB != null
                    ? TextureTweenBlender.sampleNearest(specularB, x, y, destination.width, destination.height)
                    : DEFAULT_SPECULAR_RGBA;
                float weightB = computeChannelWeight(x, y, destination.width, destination.height, clampedProgress, mode, settings, seed, coordinates);
                int mixed = lerpRawRgba(specRgbaA, specRgbaB, weightB);

                if (pbrGlow && glowStrength > 0F)
                {
                    int colA = TextureTweenBlender.sampleNearest(albedoA, x, y, destination.width, destination.height);
                    int colB = TextureTweenBlender.sampleNearest(albedoB, x, y, destination.width, destination.height);

                    if (colA != colB)
                    {
                        float boundaryActivity = 1F - Math.abs(weightB * 2F - 1F);
                        int currentEmissive = sanitizeLabPbrEmissive(mixed & 0xFF);
                        int boost = Math.round(boundaryActivity * glowStrength * 254F);
                        int boostedEmissive = Math.min(254, Math.max(currentEmissive, boost));

                        mixed = (mixed & 0xFFFFFF00) | boostedEmissive;
                    }
                }
                else
                {
                    int sanitizedEmissive = sanitizeLabPbrEmissive(mixed & 0xFF);
                    mixed = (mixed & 0xFFFFFF00) | sanitizedEmissive;
                }

                destination.setRgba(x, y, mixed);
            }
        }
    }

    private static float computeChannelWeight(
        int x,
        int y,
        int width,
        int height,
        float progress,
        int mode,
        TextureTweenSettings settings,
        int seed,
        TextureCoordinates coordinates
    )
    {
        float effectiveProgress = settings.isReverse() ? 1F - progress : progress;

        if (mode == TextureTweenMode.COLOR_BLEND)
        {
            return effectiveProgress;
        }

        int blockSize = settings.getBlockSize();

        if (mode == TextureTweenMode.PIXEL_DISSOLVE)
        {
            float threshold = TextureTweenBlender.blockNoise(x / blockSize, y / blockSize, seed);
            float distance = progress - threshold;
            float band = 0.08F;
            float smooth = clamp01((distance + band) / (band * 2F));

            return settings.isReverse() ? 1F - smooth : smooth;
        }

        if (mode == TextureTweenMode.DISSIPATION)
        {
            int sampleX = Math.min(width - 1, (x / blockSize) * blockSize + blockSize / 2);
            int sampleY = Math.min(height - 1, (y / blockSize) * blockSize + blockSize / 2);
            boolean use3D = coordinates != null && coordinates.width() == width && coordinates.height() == height && coordinates.isMapped(sampleX, sampleY);
            float dx;
            float dy;
            float dz = 0F;
            float maxDistance;

            if (use3D)
            {
                dx = coordinates.u(sampleX, sampleY) - settings.getOriginX();
                dy = coordinates.v(sampleX, sampleY) - settings.getOriginY();
                dz = coordinates.z(sampleX, sampleY) - settings.getOriginZ();
                maxDistance = 1.7320508F;
            }
            else
            {
                float nx = width <= 1 ? 0.5F : (sampleX + 0.5F) / (float) width;
                float ny = height <= 1 ? 0.5F : (sampleY + 0.5F) / (float) height;
                dx = nx - settings.getOriginX();
                dy = ny - settings.getOriginY();
                maxDistance = 1.4142135F;
            }

            float normalizedDistance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) / maxDistance;
            float jitter = (TextureTweenBlender.blockNoise(sampleX / blockSize, sampleY / blockSize, seed) - 0.5F) * 0.14F;
            float activation = clamp01(normalizedDistance * 0.88F + jitter);
            float signed = (effectiveProgress * 1.16F) - activation;
            float bandWidth = 0.12F;

            return clamp01((signed + bandWidth) / (bandWidth * 2F));
        }

        return effectiveProgress >= 1F ? 1F : 0F;
    }

    private static int interpolateNormalPixel(int rgbaA, int rgbaB, float t, int albedoAlpha)
    {
        float clampedT = clamp01(t);

        float ax = (((rgbaA >>> 24) & 0xFF) / 255F) * 2F - 1F;
        float ay = (((rgbaA >>> 16) & 0xFF) / 255F) * 2F - 1F;
        float az = (((rgbaA >>> 8) & 0xFF) / 255F) * 2F - 1F;

        float bx = (((rgbaB >>> 24) & 0xFF) / 255F) * 2F - 1F;
        float by = (((rgbaB >>> 16) & 0xFF) / 255F) * 2F - 1F;
        float bz = (((rgbaB >>> 8) & 0xFF) / 255F) * 2F - 1F;

        float nx = ax + (bx - ax) * clampedT;
        float ny = ay + (by - ay) * clampedT;
        float nz = az + (bz - az) * clampedT;
        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);

        if (length > 1.0E-5F)
        {
            nx /= length;
            ny /= length;
            nz /= length;
        }
        else
        {
            nx = 0F;
            ny = 0F;
            nz = 1F;
        }

        int outR = clampByte(Math.round((nx * 0.5F + 0.5F) * 255F));
        int outG = clampByte(Math.round((ny * 0.5F + 0.5F) * 255F));
        int outB = clampByte(Math.round((nz * 0.5F + 0.5F) * 255F));
        int aA = rgbaA & 0xFF;
        int bA = rgbaB & 0xFF;
        int heightAlpha = clampByte(Math.round(aA + (bA - aA) * clampedT));
        int outA = Math.min(albedoAlpha, heightAlpha);

        return (outR << 24) | (outG << 16) | (outB << 8) | outA;
    }

    private static int lerpRawRgba(int rgbaA, int rgbaB, float t)
    {
        float clampedT = clamp01(t);
        int aR = (rgbaA >>> 24) & 0xFF;
        int aG = (rgbaA >>> 16) & 0xFF;
        int aB = (rgbaA >>> 8) & 0xFF;
        int aA = rgbaA & 0xFF;

        int bR = (rgbaB >>> 24) & 0xFF;
        int bG = (rgbaB >>> 16) & 0xFF;
        int bB = (rgbaB >>> 8) & 0xFF;
        int bA = rgbaB & 0xFF;

        int outR = clampByte(Math.round(aR + (bR - aR) * clampedT));
        int outG = clampByte(Math.round(aG + (bG - aG) * clampedT));
        int outB = clampByte(Math.round(aB + (bB - aB) * clampedT));
        int outA = clampByte(Math.round(aA + (bA - aA) * clampedT));

        return (outR << 24) | (outG << 16) | (outB << 8) | outA;
    }

    private static int sanitizeLabPbrEmissive(int alpha)
    {
        return alpha == 255 ? 0 : clampByte(alpha);
    }

    private static int clampByte(int value)
    {
        return Math.max(0, Math.min(255, value));
    }

    private static float clamp01(float value)
    {
        return Math.max(0F, Math.min(1F, value));
    }
}
