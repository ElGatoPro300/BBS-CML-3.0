package mchorse.bbs_mod.utils.keyframes.texture;

/** Shared transition mask and flash-weight math for albedo and PBR tweening. */
public final class TextureTweenMask
{
    public static final float PIXEL_DISSOLVE_BAND = 0.08F;
    public static final float DISSIPATION_BAND = 0.12F;
    public static final float MIN_DISSIPATION_BAND = 0.0005F;
    /** Normal half width of the glow along the edge of a dissipation. It does not narrow with the edge hardness. */
    public static final float DISSIPATION_FLASH_BAND = 0.12F;

    /* Below this share of the band the glow is over, so rounding does not leave a solid glow at the ends of a tween */
    private static final float MIN_FLASH_RAMP = 0.0001F;

    private TextureTweenMask()
    {}

    /** @return the width of the soft band of the dissipation: the full one at 0 hardness, a hair at 1 (each pixel is one or the other) */
    public static float dissipationBand(TextureTweenStyle style)
    {
        return Math.max(MIN_DISSIPATION_BAND, DISSIPATION_BAND * (1F - style.edgeHardness()));
    }

    /** @return how far a pixel has crossed the edge of the dissipation, from 0 to 1 */
    public static float dissipationLocalT(float signed, TextureTweenStyle style)
    {
        float band = dissipationBand(style);

        return clamp01((signed + band) / (band * 2F));
    }

    /** @return the half width of the glow of a dissipation */
    public static float dissipationFlashBand(TextureTweenStyle style)
    {
        return DISSIPATION_FLASH_BAND * style.flashWidth();
    }

    /** @return the weight of the glow at a signed distance to the edge: full on it, none past {@link #dissipationFlashBand} */
    public static float dissipationFlashWeight(float signed, TextureTweenStyle style)
    {
        return flashWeightAt(Math.abs(signed), dissipationFlashBand(style), style);
    }

    /** @return the weight of the glow of a pixel dissolve at a distance to its threshold */
    public static float dissolveFlashWeight(float distance, TextureTweenStyle style)
    {
        return flashWeightAt(distance, PIXEL_DISSOLVE_BAND * style.flashWidth(), style);
    }

    /** A ramp from the edge to the end of the band, which the flash hardness steepens into a solid stripe. */
    private static float flashWeightAt(float distance, float band, TextureTweenStyle style)
    {
        if (band <= 0F)
        {
            return 0F;
        }

        float ramp = 1F - distance / band;

        if (ramp <= MIN_FLASH_RAMP)
        {
            return 0F;
        }

        float soft = 1F - style.flashHardness();

        return soft <= 0F ? 1F : clamp01(ramp / soft);
    }

    /** @return how far the wave is past a pixel (negative while it has not reached it), in the units of the activation */
    public static float computeDissipationSigned(
        int x,
        int y,
        int width,
        int height,
        float progress,
        TextureTweenStyle style,
        int seed,
        TextureCoordinates coordinates
    )
    {
        int blockSize = style.blockSize();
        int sampleX = Math.min(width - 1, (x / blockSize) * blockSize + blockSize / 2);
        int sampleY = Math.min(height - 1, (y / blockSize) * blockSize + blockSize / 2);
        boolean use3D = coordinates != null
            && coordinates.width() == width
            && coordinates.height() == height
            && coordinates.isMapped(sampleX, sampleY);

        DissipationActivations kept = coordinates instanceof DissipationActivations cache && cache.width() == width && cache.height() == height ? cache : null;
        float activation = kept == null ? Float.NaN : kept.get(x, y);

        if (Float.isNaN(activation))
        {
            activation = computeActivation(sampleX, sampleY, width, height, style, seed, coordinates, use3D);

            if (kept != null)
            {
                kept.keep(x, y, activation);
            }
        }

        /* The wave starts and ends far enough that neither the edge nor its glow shows at progress 0 and 1 */
        float margin = style.flash() ? Math.max(dissipationFlashBand(style), dissipationBand(style)) : dissipationBand(style);
        float wavePosition = clamp01(progress) * (1F + 2F * margin) - margin;

        return wavePosition - activation;
    }

    /** When the wave reaches a block, from 0 to 1. */
    private static float computeActivation(
        int sampleX,
        int sampleY,
        int width,
        int height,
        TextureTweenStyle style,
        int seed,
        TextureCoordinates coordinates,
        boolean use3D
    )
    {
        int blockSize = style.blockSize();
        float reach = coordinates instanceof DissipationActivations wave ? wave.reach() : 0F;
        float normalizedDistance = computeNormalizedDistance(
            sampleX,
            sampleY,
            width,
            height,
            style.originX(),
            style.originY(),
            style.originZ(),
            coordinates,
            use3D,
            reach
        );
        float jitter = (blockNoise(sampleX / blockSize, sampleY / blockSize, seed) - 0.5F) * 0.14F;
        float activation = clamp01(normalizedDistance * 0.88F + jitter);

        if (style.reverse() && style.replace())
        {
            activation = 1F - activation;
        }

        return activation;
    }

    public static float computePixelDissolveThreshold(int x, int y, TextureTweenStyle style, int seed)
    {
        int blockSize = style.blockSize();
        float noise = blockNoise(x / blockSize, y / blockSize, seed);

        return style.reverse() ? 1F - noise : noise;
    }

    public static float computeFlashWeight(
        int x,
        int y,
        int width,
        int height,
        float progress,
        TextureTweenStyle style,
        int seed,
        TextureCoordinates coordinates
    )
    {
        float clampedProgress = clamp01(progress);
        int mode = style.mode();

        if (mode == TextureTweenMode.COLOR_BLEND)
        {
            return (1F - Math.abs(clampedProgress * 2F - 1F)) * 0.85F;
        }

        if (mode == TextureTweenMode.PIXEL_DISSOLVE)
        {
            float threshold = computePixelDissolveThreshold(x, y, style, seed);

            return dissolveFlashWeight(Math.abs(clampedProgress - threshold), style);
        }

        if (mode == TextureTweenMode.DISSIPATION)
        {
            return dissipationFlashWeight(computeDissipationSigned(x, y, width, height, clampedProgress, style, seed, coordinates), style);
        }

        return 0F;
    }

    public static float computePbrChannelWeight(
        int x,
        int y,
        int width,
        int height,
        float progress,
        TextureTweenStyle style,
        int seed,
        TextureCoordinates coordinates
    )
    {
        float clampedProgress = clamp01(progress);
        int mode = style.mode();

        if (mode == TextureTweenMode.COLOR_BLEND)
        {
            return clampedProgress;
        }

        if (mode == TextureTweenMode.PIXEL_DISSOLVE)
        {
            float threshold = computePixelDissolveThreshold(x, y, style, seed);

            return clampedProgress >= threshold ? 1F : 0F;
        }

        if (mode == TextureTweenMode.DISSIPATION)
        {
            if (!style.replace())
            {
                return style.reverse() ? 1F : 0F;
            }

            return dissipationLocalT(computeDissipationSigned(x, y, width, height, clampedProgress, style, seed, coordinates), style);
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
        boolean use3D,
        float reach
    )
    {
        if (use3D)
        {
            float dx = coordinates.u(sampleX, sampleY) - originX;
            float dy = coordinates.v(sampleX, sampleY) - originY;
            float dz = coordinates.z(sampleX, sampleY) - originZ;

            return waveDistance(dx, dy, dz, 1F, reach);
        }

        float nx = width <= 1 ? 0.5F : (sampleX + 0.5F) / (float) width;
        float ny = height <= 1 ? 0.5F : (sampleY + 0.5F) / (float) height;
        float dx = nx - originX;
        float dy = ny - originY;

        return waveDistance(dx, dy, 0F, 0F, reach);
    }

    /**
     * The distance of an offset over the one the wave covers: {@code reach}, or while there is none the diagonal of the box,
     * whose depth is {@code depth} (0 on the plane of an image).
     */
    private static float waveDistance(float dx, float dy, float dz, float depth, float reach)
    {
        /* Every wave is stretched as its box until the shape and the sides of the box are given to the generator */
        TextureWaveShape shape = TextureWaveShape.ELLIPSE;

        return shape.distance(dx, dy, dz, 1F, 1F) / (reach > 0F ? reach : shape.distance(1F, 1F, depth, 1F, 1F));
    }
}
