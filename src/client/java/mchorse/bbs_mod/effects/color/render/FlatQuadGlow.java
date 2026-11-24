package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.utils.colors.Color;

/**
 * What a flat form that builds its quad with vertex colors (a billboard, a framebuffer) needs to draw a glow. The glow asks for a color brighter than 1 (the
 * color times the intensity) and adds it over the form; a vertex color is a byte, so a value past 1 does not fit and wraps (the brightness would start over
 * at every whole number of the intensity). The quad is drawn instead as many times as the brightness is, each with a color that fits, and the blend of the
 * glow (additive) adds them, so the brightness accumulates.
 */
public final class FlatQuadGlow
{
    /** The most passes of one quad: a brighter glow is cut to this many times the color. */
    private static final int MAX_PASSES = 32;

    private static int capturing;

    private FlatQuadGlow()
    {}

    /**
     * Runs the capture of the halo: the quad is drawn once into the target of the halo with no blend (what it writes is the radiance itself), and a
     * brightness past 1 goes in the color of the program ({@link #isCapturing}) and not in more passes, which would only write over each other.
     */
    public static void capturing(Runnable draw)
    {
        capturing += 1;

        try
        {
            draw.run();
        }
        finally
        {
            capturing -= 1;
        }
    }

    public static boolean isCapturing()
    {
        return capturing > 0;
    }

    /** @return whether the draw is a redraw or a capture that sets its own blend, which the quad must not replace with the default one */
    public static boolean ownsBlend()
    {
        return capturing > 0 || ModelSurfaceColorPass.isRedrawing();
    }

    /** @return the color with its brightness taken out ({@link #factor}), for a vertex; the program is given the factor as its color */
    public static Color scaled(Color color, float factor)
    {
        return new Color().set(color.r / factor, color.g / factor, color.b / factor, color.a);
    }

    /** @return how many times brighter the color is than a vertex can hold, at least 1 (with no upper limit) */
    public static float factor(Color color)
    {
        return Math.max(1F, Math.max(color.r, Math.max(color.g, color.b)));
    }

    /** @return the passes of a draw: one per unit of brightness, up to the limit (past it the color of the program carries the rest, see {@link #extra}) */
    public static int passes(float factor)
    {
        return Math.min(MAX_PASSES, (int) Math.ceil(factor));
    }

    /** @return the multiplier the color of the program gives to each pass, when the brightness is past what the passes hold (1 otherwise) */
    public static float extra(float factor)
    {
        return factor > MAX_PASSES ? factor / MAX_PASSES : 1F;
    }

    /**
     * @return what the color of the program is set to for a draw of the glow: the whole brightness in a capture (one draw), the part the passes cannot hold in
     *         a redraw, or 1 (the color is left as it is) when the brightness goes in the emission of a pack
     */
    public static float modulator(boolean capture, boolean boosted, float factor)
    {
        return capture ? factor : boosted ? 1F : extra(factor);
    }

    /** @return the color of one pass: the passes add up to the whole color, and the alpha is the one of the color in each */
    public static Color pass(Color color, float factor, int index)
    {
        if (factor > MAX_PASSES)
        {
            return scaled(color, factor);
        }

        float weight = Math.min(1F, factor - index) / factor;

        return new Color().set(color.r * weight, color.g * weight, color.b * weight, color.a);
    }
}
