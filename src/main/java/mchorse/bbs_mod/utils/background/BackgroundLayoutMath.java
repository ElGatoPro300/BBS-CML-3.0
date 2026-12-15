package mchorse.bbs_mod.utils.background;

/**
 * Pure-Java layout and UV geometry helpers for background image fitting and color blending.
 */
public final class BackgroundLayoutMath
{
    public record ImageDrawRect(float x, float y, float w, float h, float u1, float v1, float u2, float v2)
    {}

    /**
     * Computes destination coordinates and texture-pixel UV bounds for a background image.
     *
     * @param fit scaling strategy
     * @param areaX target area left X
     * @param areaY target area top Y
     * @param areaW target area width
     * @param areaH target area height
     * @param texW source texture width in pixels
     * @param texH source texture height in pixels
     * @param parallaxX normalized horizontal parallax offset in [-1, 1]
     * @param parallaxY normalized vertical parallax offset in [-1, 1]
     * @param parallaxStrength fractional overscan / pan margin (0 disables parallax shift)
     */
    public static ImageDrawRect computeImageRect(
        BackgroundImageFit fit,
        float areaX,
        float areaY,
        float areaW,
        float areaH,
        int texW,
        int texH,
        float parallaxX,
        float parallaxY,
        float parallaxStrength
    )
    {
        if (areaW <= 0F || areaH <= 0F || texW <= 0 || texH <= 0)
        {
            return new ImageDrawRect(areaX, areaY, Math.max(0F, areaW), Math.max(0F, areaH), 0F, 0F, Math.max(1, texW), Math.max(1, texH));
        }

        BackgroundImageFit resolved = fit == null ? BackgroundImageFit.COVER : fit;
        float clampedPx = Math.max(-1F, Math.min(1F, parallaxX));
        float clampedPy = Math.max(-1F, Math.min(1F, parallaxY));
        float strength = Math.max(0F, Math.min(0.15F, parallaxStrength));

        if (resolved == BackgroundImageFit.STRETCH)
        {
            return new ImageDrawRect(areaX, areaY, areaW, areaH, 0F, 0F, texW, texH);
        }

        if (resolved == BackgroundImageFit.CONTAIN)
        {
            float scale = Math.min(areaW / texW, areaH / texH);
            float drawW = texW * scale;
            float drawH = texH * scale;
            float drawX = areaX + (areaW - drawW) * 0.5F;
            float drawY = areaY + (areaH - drawH) * 0.5F;

            return new ImageDrawRect(drawX, drawY, drawW, drawH, 0F, 0F, texW, texH);
        }

        if (resolved == BackgroundImageFit.TILE)
        {
            float shiftX = clampedPx * texW * strength;
            float shiftY = clampedPy * texH * strength;

            return new ImageDrawRect(areaX, areaY, areaW, areaH, shiftX, shiftY, shiftX + areaW, shiftY + areaH);
        }

        /* COVER: preserve aspect ratio, fill full area, and crop symmetrically with optional parallax overscan */
        float zoom = 1F + strength * 2F;
        float scale = Math.max(areaW / texW, areaH / texH) * zoom;
        float visibleTexW = areaW / scale;
        float visibleTexH = areaH / scale;
        float slackX = Math.max(0F, texW - visibleTexW);
        float slackY = Math.max(0F, texH - visibleTexH);

        float u1 = slackX * 0.5F + clampedPx * slackX * 0.5F;
        float v1 = slackY * 0.5F + clampedPy * slackY * 0.5F;

        u1 = Math.max(0F, Math.min(slackX, u1));
        v1 = Math.max(0F, Math.min(slackY, v1));

        return new ImageDrawRect(areaX, areaY, areaW, areaH, u1, v1, u1 + visibleTexW, v1 + visibleTexH);
    }

    public static int blendRgb(int rgbA, int rgbB, float t)
    {
        float factor = Math.max(0F, Math.min(1F, t));
        int rA = (rgbA >> 16) & 0xFF;
        int gA = (rgbA >> 8) & 0xFF;
        int bA = rgbA & 0xFF;
        int rB = (rgbB >> 16) & 0xFF;
        int gB = (rgbB >> 8) & 0xFF;
        int bB = rgbB & 0xFF;

        int r = Math.round(rA + (rB - rA) * factor);
        int g = Math.round(gA + (gB - gA) * factor);
        int b = Math.round(bA + (bB - bA) * factor);

        return ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    private BackgroundLayoutMath()
    {}
}
