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

    private FlatQuadGlow()
    {}

    /** @return whether the draw is a redraw that sets its own blend (a glow or a luminous paint), which the quad must not replace with the default one */
    public static boolean ownsBlend()
    {
        return ModelSurfaceColorPass.isRedrawing();
    }

    /** @return how many times brighter the color is than a vertex can hold, at least 1 and at most the passes allowed */
    public static float factor(Color color)
    {
        return Math.min(MAX_PASSES, Math.max(1F, Math.max(color.r, Math.max(color.g, color.b))));
    }

    public static int passes(float factor)
    {
        return (int) Math.ceil(factor);
    }

    /** @return the color of one pass: the passes add up to the whole color, and the alpha is the one of the color in each */
    public static Color pass(Color color, float factor, int index)
    {
        float weight = Math.min(1F, factor - index) / factor;

        return new Color().set(color.r * weight, color.g * weight, color.b * weight, color.a);
    }
}
