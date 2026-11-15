package mchorse.bbs_mod.utils.keyframes.texture;

import mchorse.bbs_mod.utils.resources.Pixels;

/** Texture tweening pixel blender (color blend, pixel dissolve, 3D dissipation, flash).
 * Adapted from BBSPPP, Copyright (c) 2026 Gbeic, MIT; see licenses/BBSPPP.md. */
public final class TextureTweenBlender
{
    private TextureTweenBlender()
    {}

    public static void blendColor(Pixels sourceA, Pixels sourceB, Pixels destination, float progress, TextureTweenSettings settings)
    {
        float clampedProgress = clamp01(progress);
        float effectiveProgress = settings.isReverse() ? 1F - clampedProgress : clampedProgress;
        boolean flash = settings.isFlash();
        int flashColor = settings.getFlashColor();

        for (int y = 0; y < destination.height; y++)
        {
            for (int x = 0; x < destination.width; x++)
            {
                int rgbaA = sampleNearest(sourceA, x, y, destination.width, destination.height);
                int rgbaB = sampleNearest(sourceB, x, y, destination.width, destination.height);

                destination.setRgba(x, y, blendColorPixel(rgbaA, rgbaB, effectiveProgress, flash, flashColor));
            }
        }
    }

    public static void blendPixelDissolve(Pixels sourceA, Pixels sourceB, Pixels destination, float progress, TextureTweenSettings settings, int seed)
    {
        float clampedProgress = clamp01(progress);
        int blockSize = settings.getBlockSize();
        boolean reverse = settings.isReverse();
        boolean flash = settings.isFlash();
        int flashColor = settings.getFlashColor();

        for (int y = 0; y < destination.height; y++)
        {
            int blockY = y / blockSize;

            for (int x = 0; x < destination.width; x++)
            {
                int blockX = x / blockSize;
                int rgbaA = sampleNearest(sourceA, x, y, destination.width, destination.height);
                int rgbaB = sampleNearest(sourceB, x, y, destination.width, destination.height);

                if (rgbaA == rgbaB)
                {
                    destination.setRgba(x, y, rgbaB);
                    continue;
                }

                float threshold = blockNoise(blockX, blockY, seed);
                boolean targetB = reverse ? clampedProgress <= threshold : clampedProgress >= threshold;
                float edgeDistance = Math.abs(clampedProgress - threshold);

                if (flash && edgeDistance < 0.08F)
                {
                    float flashMix = 1F - edgeDistance / 0.08F;
                    int base = targetB ? rgbaB : rgbaA;

                    destination.setRgba(x, y, mixWithFlash(base, rgbaA, rgbaB, flashColor, flashMix));
                }
                else
                {
                    destination.setRgba(x, y, targetB ? rgbaB : rgbaA);
                }
            }
        }
    }

    public static void blendDissipation(
        Pixels sourceA,
        Pixels sourceB,
        Pixels destination,
        float progress,
        TextureTweenSettings settings,
        int seed,
        TextureCoordinates coordinates
    )
    {
        float clampedProgress = clamp01(progress);
        int blockSize = settings.getBlockSize();
        boolean reverse = settings.isReverse();
        boolean replace = settings.isReplace();
        boolean flash = settings.isFlash();
        int flashColor = settings.getFlashColor();
        float originX = settings.getOriginX();
        float originY = settings.getOriginY();
        float originZ = settings.getOriginZ();
        boolean use3D = coordinates != null && coordinates.width() == destination.width && coordinates.height() == destination.height;
        float maxDistance = use3D ? 1.7320508F : 1.4142135F;

        for (int y = 0; y < destination.height; y++)
        {
            int sampleY = Math.min(destination.height - 1, (y / blockSize) * blockSize + blockSize / 2);

            for (int x = 0; x < destination.width; x++)
            {
                int sampleX = Math.min(destination.width - 1, (x / blockSize) * blockSize + blockSize / 2);
                int rgbaA = sampleNearest(sourceA, x, y, destination.width, destination.height);
                int rgbaB = sampleNearest(sourceB, x, y, destination.width, destination.height);

                if (replace && rgbaA == rgbaB)
                {
                    destination.setRgba(x, y, rgbaB);
                    continue;
                }

                float normalizedDistance = computeDistance(sampleX, sampleY, destination.width, destination.height, originX, originY, originZ, coordinates, use3D) / maxDistance;
                float jitter = (blockNoise(sampleX / blockSize, sampleY / blockSize, seed) - 0.5F) * 0.14F;
                float activation = clamp01(normalizedDistance * 0.88F + jitter);
                float waveProgress = reverse ? 1F - clampedProgress : clampedProgress;
                float signed = (waveProgress * 1.16F) - activation;
                float bandWidth = 0.12F;

                if (signed <= -bandWidth)
                {
                    destination.setRgba(x, y, rgbaA);
                }
                else if (signed >= bandWidth)
                {
                    destination.setRgba(x, y, replace ? rgbaB : 0x00000000);
                }
                else
                {
                    float localT = clamp01((signed + bandWidth) / (bandWidth * 2F));
                    int target = replace ? rgbaB : (rgbaA & 0xFFFFFF00);
                    int mixed = lerpRgba(rgbaA, target, localT);

                    if (flash)
                    {
                        float flashWeight = 1F - Math.abs(localT * 2F - 1F);
                        mixed = mixWithFlash(mixed, rgbaA, replace ? rgbaB : rgbaA, flashColor, flashWeight);
                    }

                    destination.setRgba(x, y, mixed);
                }
            }
        }
    }

    private static float computeDistance(
        int x,
        int y,
        int width,
        int height,
        float originX,
        float originY,
        float originZ,
        TextureCoordinates coordinates,
        boolean use3D
    )
    {
        if (use3D && coordinates.isMapped(x, y))
        {
            float dx = coordinates.u(x, y) - originX;
            float dy = coordinates.v(x, y) - originY;
            float dz = coordinates.z(x, y) - originZ;

            return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        float nx = width <= 1 ? 0.5F : (x + 0.5F) / (float) width;
        float ny = height <= 1 ? 0.5F : (y + 0.5F) / (float) height;
        float dx = nx - originX;
        float dy = ny - originY;

        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private static int blendColorPixel(int rgbaA, int rgbaB, float t, boolean flash, int flashColor)
    {
        int mixed = lerpRgba(rgbaA, rgbaB, t);

        if (!flash || rgbaA == rgbaB)
        {
            return mixed;
        }

        float flashWeight = 1F - Math.abs(t * 2F - 1F);

        return mixWithFlash(mixed, rgbaA, rgbaB, flashColor, flashWeight * 0.85F);
    }

    private static int mixWithFlash(int baseRgba, int rgbaA, int rgbaB, int flashRgb, float weight)
    {
        float clampedWeight = clamp01(weight);
        int baseR = (baseRgba >>> 24) & 0xFF;
        int baseG = (baseRgba >>> 16) & 0xFF;
        int baseB = (baseRgba >>> 8) & 0xFF;
        int baseA = baseRgba & 0xFF;
        int maxAlpha = Math.max(rgbaA & 0xFF, rgbaB & 0xFF);

        if (maxAlpha <= 0)
        {
            return 0;
        }

        int flashR = (flashRgb >>> 16) & 0xFF;
        int flashG = (flashRgb >>> 8) & 0xFF;
        int flashB = flashRgb & 0xFF;

        int outR = Math.round(baseR + (flashR - baseR) * clampedWeight);
        int outG = Math.round(baseG + (flashG - baseG) * clampedWeight);
        int outB = Math.round(baseB + (flashB - baseB) * clampedWeight);
        int outA = Math.round(baseA + (maxAlpha - baseA) * clampedWeight);

        return (clampByte(outR) << 24) | (clampByte(outG) << 16) | (clampByte(outB) << 8) | clampByte(outA);
    }

    public static int sampleNearest(Pixels pixels, int x, int y, int targetWidth, int targetHeight)
    {
        if (pixels == null || pixels.width <= 0 || pixels.height <= 0)
        {
            return 0;
        }

        int srcX = targetWidth <= 1 ? 0 : Math.min(pixels.width - 1, (x * pixels.width) / targetWidth);
        int srcY = targetHeight <= 1 ? 0 : Math.min(pixels.height - 1, (y * pixels.height) / targetHeight);

        return pixels.getRgba(srcX, srcY);
    }

    public static int lerpRgba(int rgbaA, int rgbaB, float t)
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

        float outAF = aA + (bA - aA) * clampedT;
        int outA = clampByte(Math.round(outAF));

        if (outA <= 0)
        {
            return 0;
        }

        float weightA = (aA / 255F) * (1F - clampedT);
        float weightB = (bA / 255F) * clampedT;
        float weightSum = weightA + weightB;
        int outR;
        int outG;
        int outB;

        if (weightSum > 1.0E-5F)
        {
            outR = clampByte(Math.round((aR * weightA + bR * weightB) / weightSum));
            outG = clampByte(Math.round((aG * weightA + bG * weightB) / weightSum));
            outB = clampByte(Math.round((aB * weightA + bB * weightB) / weightSum));
        }
        else
        {
            outR = clampByte(Math.round(aR + (bR - aR) * clampedT));
            outG = clampByte(Math.round(aG + (bG - aG) * clampedT));
            outB = clampByte(Math.round(aB + (bB - aB) * clampedT));
        }

        return (outR << 24) | (outG << 16) | (outB << 8) | outA;
    }

    public static float blockNoise(int x, int y, int seed)
    {
        int hash = x * 0x1F123BB5 ^ y * 0x5F356495 ^ seed * 0x27D4EB2D;
        hash ^= hash >>> 15;
        hash *= 0x85EBCA6B;
        hash ^= hash >>> 13;
        hash *= 0xC2B2AE35;
        hash ^= hash >>> 16;

        return ((hash >>> 8) & 0xFFFFFF) / (float) 0x1000000;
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
