package mchorse.bbs_mod.effects.color;

import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;

/** Immutable, pre-lighting texture adjustments. Hue is stored in degrees, including full turns. */
public record ColorEffects(float brightness, float contrast, float hue, float saturation, SpatialColorMask mask,
    SurfaceColor paint, SurfaceColor glow)
{
    public static final ColorEffects DEFAULT = new ColorEffects(0F, 1F, 0F, 1F);
    public static final float MAX_HUE = 3600F;

    private static float finiteOrDefault(float value, float neutral)
    {
        return Float.isFinite(value) ? value : neutral;
    }

    public ColorEffects
    {
        brightness = finiteOrDefault(brightness, 0F);
        contrast = finiteOrDefault(contrast, 1F);
        hue = Math.max(-MAX_HUE, Math.min(MAX_HUE, finiteOrDefault(hue, 0F)));
        saturation = finiteOrDefault(saturation, 1F);
        mask = mask == null ? SpatialColorMask.DISABLED : mask;
        paint = paint == null ? SurfaceColor.DISABLED : paint;
        glow = glow == null ? SurfaceColor.DISABLED : glow;
    }

    public ColorEffects(float brightness, float contrast, float hue, float saturation)
    {
        this(brightness, contrast, hue, saturation, SpatialColorMask.DISABLED);
    }

    public ColorEffects(float brightness, float contrast, float hue, float saturation, SpatialColorMask mask)
    {
        this(brightness, contrast, hue, saturation, mask, SurfaceColor.DISABLED, SurfaceColor.DISABLED);
    }

    public boolean isNeutral()
    {
        return this.brightness == 0F && this.contrast == 1F
            && this.hue % 360F == 0F && this.saturation == 1F
            && this.paint.intensity() == 0F && this.glow.intensity() == 0F;
    }
}
