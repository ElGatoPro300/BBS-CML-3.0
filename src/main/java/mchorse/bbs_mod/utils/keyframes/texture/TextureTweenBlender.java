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
        float clampedProgress = TextureTweenMask.clamp01(progress);
        boolean flash = settings.isFlash();
        int flashColor = settings.getFlashColor();

        for (int y = 0; y < destination.height; y++)
        {
            for (int x = 0; x < destination.width; x++)
            {
                int rgbaA = sampleNearest(sourceA, x, y, destination.width, destination.height);
                int rgbaB = sampleNearest(sourceB, x, y, destination.width, destination.height);

                destination.setRgba(x, y, blendColorPixel(rgbaA, rgbaB, clampedProgress, flash, flashColor));
            }
        }
    }

    public static void blendPixelDissolve(Pixels sourceA, Pixels sourceB, Pixels destination, float progress, TextureTweenSettings settings, int seed)
    {
        float clampedProgress = TextureTweenMask.clamp01(progress);
        boolean flash = settings.isFlash();
        int flashColor = settings.getFlashColor();

        for (int y = 0; y < destination.height; y++)
        {
            for (int x = 0; x < destination.width; x++)
            {
                int rgbaA = sampleNearest(sourceA, x, y, destination.width, destination.height);
                int rgbaB = sampleNearest(sourceB, x, y, destination.width, destination.height);

                if (rgbaA == rgbaB)
                {
                    destination.setRgba(x, y, rgbaB);
                    continue;
                }

                float threshold = TextureTweenMask.computePixelDissolveThreshold(x, y, settings, seed);
                boolean targetB = clampedProgress >= threshold;
                float edgeDistance = Math.abs(clampedProgress - threshold);

                if (flash && edgeDistance < TextureTweenMask.PIXEL_DISSOLVE_BAND)
                {
                    float flashMix = 1F - edgeDistance / TextureTweenMask.PIXEL_DISSOLVE_BAND;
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
        float clampedProgress = TextureTweenMask.clamp01(progress);
        boolean reverse = settings.isReverse();
        boolean replace = settings.isReplace();
        boolean flash = settings.isFlash();
        int flashColor = settings.getFlashColor();

        for (int y = 0; y < destination.height; y++)
        {
            for (int x = 0; x < destination.width; x++)
            {
                int rgbaA = sampleNearest(sourceA, x, y, destination.width, destination.height);
                int rgbaB = sampleNearest(sourceB, x, y, destination.width, destination.height);

                if (replace && rgbaA == rgbaB)
                {
                    destination.setRgba(x, y, rgbaB);
                    continue;
                }

                float localT = TextureTweenMask.computeDissipationLocalT(
                    x,
                    y,
                    destination.width,
                    destination.height,
                    clampedProgress,
                    settings,
                    seed,
                    coordinates
                );

                destination.setRgba(x, y, resolveDissipationPixel(rgbaA, rgbaB, localT, replace, reverse, flash, flashColor));
            }
        }
    }

    private static int resolveDissipationPixel(
        int rgbaA,
        int rgbaB,
        float localT,
        boolean replace,
        boolean reverse,
        boolean flash,
        int flashColor
    )
    {
        if (replace)
        {
            if (localT <= 0F)
            {
                return rgbaA;
            }

            if (localT >= 1F)
            {
                return rgbaB;
            }

            int mixed = lerpRgba(rgbaA, rgbaB, localT);

            if (flash)
            {
                float flashWeight = 1F - Math.abs(localT * 2F - 1F);

                mixed = mixWithFlash(mixed, rgbaA, rgbaB, flashColor, flashWeight);
            }

            return mixed;
        }

        if (reverse)
        {
            /* Restores from transparent into the next keyframe texture (rgbaB). */
            if (localT <= 0F)
            {
                return 0x00000000;
            }

            if (localT >= 1F)
            {
                return rgbaB;
            }

            int mixed = lerpRgba(rgbaB & 0xFFFFFF00, rgbaB, localT);

            if (flash)
            {
                float flashWeight = 1F - Math.abs(localT * 2F - 1F);

                mixed = mixWithFlash(mixed, rgbaB, rgbaB, flashColor, flashWeight);
            }

            return mixed;
        }

        /* Dissipates from rgbaA into transparent. */
        if (localT <= 0F)
        {
            return rgbaA;
        }

        if (localT >= 1F)
        {
            return 0x00000000;
        }

        int mixed = lerpRgba(rgbaA, rgbaA & 0xFFFFFF00, localT);

        if (flash)
        {
            float flashWeight = 1F - Math.abs(localT * 2F - 1F);

            mixed = mixWithFlash(mixed, rgbaA, rgbaA, flashColor, flashWeight);
        }

        return mixed;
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
        float clampedWeight = TextureTweenMask.clamp01(weight);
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

        /* The flash recolors the pixel: its opacity stays the one the tween gave it (a transparent or faded pixel does not turn opaque) */
        return (clampByte(outR) << 24) | (clampByte(outG) << 16) | (clampByte(outB) << 8) | clampByte(baseA);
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
        float clampedT = TextureTweenMask.clamp01(t);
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
        return TextureTweenMask.blockNoise(x, y, seed);
    }

    private static int clampByte(int value)
    {
        return Math.max(0, Math.min(255, value));
    }
}
