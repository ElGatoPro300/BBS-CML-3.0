package mchorse.bbs_mod.modifiers.glint;

/**
 * The tint a glint draws with at a moment: the color of the style with its hue turned by {@code hue} degrees, or, in the
 * rainbow mode, a full-saturation hue that goes through the whole spectrum {@code rainbowSpeed} times a second (the color
 * of the style only gives its alpha then). A hue is circular, so an animation of the hue from 0 to 360 degrees goes
 * through every color in between instead of blending the two ends. Pure functions. Zero-UI.
 */
public final class GlintColor
{
    private GlintColor()
    {}

    /**
     * @param seconds the time of the glint clock, in seconds (only read by the rainbow mode)
     * @return the packed ARGB tint
     */
    public static int tint(GlintStyle style, double seconds)
    {
        int color = style.color();
        int alpha = color >>> 24;

        if (style.rainbow())
        {
            double turns = style.hue() / 360D + seconds * style.rainbowSpeed();

            return alpha << 24 | hsvToRgb(fraction(turns), 1F, 1F);
        }

        if (style.hue() % 360F == 0F)
        {
            return color;
        }

        float r = (color >> 16 & 255) / 255F;
        float g = (color >> 8 & 255) / 255F;
        float b = (color & 255) / 255F;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));

        /* A grey has no hue to turn */
        if (max == min)
        {
            return color;
        }

        float delta = max - min;
        float hue = max == r ? ((g - b) / delta) % 6F : max == g ? (b - r) / delta + 2F : (r - g) / delta + 4F;
        double turns = hue / 6D + style.hue() / 360D;

        return alpha << 24 | hsvToRgb(fraction(turns), delta / max, max);
    }

    private static float fraction(double turns)
    {
        double value = turns - Math.floor(turns);

        return (float) value;
    }

    /** @return the RGB (without alpha) of a hue in turns (0 to 1), a saturation and a value */
    static int hsvToRgb(float hue, float saturation, float value)
    {
        float h = hue * 6F;
        int sector = (int) Math.floor(h) % 6;
        float f = h - (float) Math.floor(h);
        float p = value * (1F - saturation);
        float q = value * (1F - f * saturation);
        float t = value * (1F - (1F - f) * saturation);
        float r;
        float g;
        float b;

        switch (sector)
        {
            case 0 -> { r = value; g = t; b = p; }
            case 1 -> { r = q; g = value; b = p; }
            case 2 -> { r = p; g = value; b = t; }
            case 3 -> { r = p; g = q; b = value; }
            case 4 -> { r = t; g = p; b = value; }
            default -> { r = value; g = p; b = q; }
        }

        return channel(r) << 16 | channel(g) << 8 | channel(b);
    }

    private static int channel(float value)
    {
        return Math.round(Math.max(0F, Math.min(1F, value)) * 255F);
    }
}
