package mchorse.bbs_mod.utils.keyframes.texture;

/** Shared transition mask and flash-weight math for albedo and PBR tweening. */
public final class TextureTweenMask
{
    public static final float PIXEL_DISSOLVE_BAND = 0.08F;
    public static final float DISSIPATION_BAND = 0.12F;
    public static final float MIN_DISSIPATION_BAND = 0.0005F;

    private static final float MAX_DIST_2D = 1.4142135F;
    private static final float MAX_DIST_3D = 1.7320508F;

    private TextureTweenMask()
    {}

    /** @return the width of the soft band of the dissipation: the full one at 0 hardness, a hair at 1 (each pixel is one or the other) */
    public static float dissipationBand(TextureTweenSettings settings)
    {
        return Math.max(MIN_DISSIPATION_BAND, DISSIPATION_BAND * (1F - settings.getEdgeHardness()));
    }

    public static float computeDissipationLocalT(
        int x,
        int y,
        int width,
        int height,
        float progress,
        TextureTweenSettings settings,
        int seed,
        TextureCoordinates coordinates
    )
    {
        int blockSize = settings.getBlockSize();
        int sampleX = Math.min(width - 1, (x / blockSize) * blockSize + blockSize / 2);
        int sampleY = Math.min(height - 1, (y / blockSize) * blockSize + blockSize / 2);
        boolean use3D = coordinates != null
            && coordinates.width() == width
            && coordinates.height() == height
            && coordinates.isMapped(sampleX, sampleY);

        float normalizedDistance = computeNormalizedDistance(
            sampleX,
            sampleY,
            width,
            height,
            settings.getOriginX(),
            settings.getOriginY(),
            settings.getOriginZ(),
            coordinates,
            use3D
        );
        float jitter = (blockNoise(sampleX / blockSize, sampleY / blockSize, seed) - 0.5F) * 0.14F;
        float activation = clamp01(normalizedDistance * 0.88F + jitter);

        if (settings.isReverse() && settings.isReplace())
        {
            activation = 1F - activation;
        }

        float band = dissipationBand(settings);
        float wavePosition = clamp01(progress) * (1F + 2F * band) - band;
        float signed = wavePosition - activation;

        return clamp01((signed + band) / (band * 2F));
    }

    public static float computePixelDissolveThreshold(int x, int y, TextureTweenSettings settings, int seed)
    {
        int blockSize = settings.getBlockSize();
        float noise = blockNoise(x / blockSize, y / blockSize, seed);

        return settings.isReverse() ? 1F - noise : noise;
    }

    public static float computeFlashWeight(
        int x,
        int y,
        int width,
        int height,
        float progress,
        TextureTweenSettings settings,
        int seed,
        TextureCoordinates coordinates
    )
    {
        float clampedProgress = clamp01(progress);
        int mode = settings.getMode();

        if (mode == TextureTweenMode.COLOR_BLEND)
        {
            return (1F - Math.abs(clampedProgress * 2F - 1F)) * 0.85F;
        }

        if (mode == TextureTweenMode.PIXEL_DISSOLVE)
        {
            float threshold = computePixelDissolveThreshold(x, y, settings, seed);
            float edgeDistance = Math.abs(clampedProgress - threshold);

            return edgeDistance < PIXEL_DISSOLVE_BAND ? 1F - edgeDistance / PIXEL_DISSOLVE_BAND : 0F;
        }

        if (mode == TextureTweenMode.DISSIPATION)
        {
            float localT = computeDissipationLocalT(x, y, width, height, clampedProgress, settings, seed, coordinates);

            return localT > 0F && localT < 1F ? 1F - Math.abs(localT * 2F - 1F) : 0F;
        }

        return 0F;
    }

    public static float computePbrChannelWeight(
        int x,
        int y,
        int width,
        int height,
        float progress,
        TextureTweenSettings settings,
        int seed,
        TextureCoordinates coordinates
    )
    {
        float clampedProgress = clamp01(progress);
        int mode = settings.getMode();

        if (mode == TextureTweenMode.COLOR_BLEND)
        {
            return clampedProgress;
        }

        if (mode == TextureTweenMode.PIXEL_DISSOLVE)
        {
            float threshold = computePixelDissolveThreshold(x, y, settings, seed);

            return clampedProgress >= threshold ? 1F : 0F;
        }

        if (mode == TextureTweenMode.DISSIPATION)
        {
            if (!settings.isReplace())
            {
                return settings.isReverse() ? 1F : 0F;
            }

            return computeDissipationLocalT(x, y, width, height, clampedProgress, settings, seed, coordinates);
        }

        return clampedProgress >= 1F ? 1F : 0F;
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

    public static float clamp01(float value)
    {
        return Math.max(0F, Math.min(1F, value));
    }

    private static float computeNormalizedDistance(
        int sampleX,
        int sampleY,
        int width,
        int height,
        float originX,
        float originY,
        float originZ,
        TextureCoordinates coordinates,
        boolean use3D
    )
    {
        if (use3D)
        {
            float dx = coordinates.u(sampleX, sampleY) - originX;
            float dy = coordinates.v(sampleX, sampleY) - originY;
            float dz = coordinates.z(sampleX, sampleY) - originZ;

            return (float) Math.sqrt(dx * dx + dy * dy + dz * dz) / MAX_DIST_3D;
        }

        float nx = width <= 1 ? 0.5F : (sampleX + 0.5F) / (float) width;
        float ny = height <= 1 ? 0.5F : (sampleY + 0.5F) / (float) height;
        float dx = nx - originX;
        float dy = ny - originY;

        return (float) Math.sqrt(dx * dx + dy * dy) / MAX_DIST_2D;
    }
}
