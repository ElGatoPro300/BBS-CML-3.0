package mchorse.bbs_mod.modifiers.glint;

/**
 * How the glint mixes with what is behind it. {@link #VANILLA} is the blend of the enchantment glint (the source color
 * squared, added); the first three lighten what is behind, so they do not show over white. {@link #ALPHA} covers it,
 * {@link #MULTIPLY}, {@link #SUBTRACT} and {@link #MINIMUM} darken it and {@link #MAXIMUM} keeps the lighter of the two. The others only apply to the own glint program, so they need no shader pack to be absent from the
 * pack's decision: with a pack the pack blends. Zero-UI.
 */
public enum GlintBlend
{
    VANILLA("vanilla"),
    ADDITIVE("additive"),
    SCREEN("screen"),
    ALPHA("alpha"),
    MULTIPLY("multiply"),
    SUBTRACT("subtract"),
    MAXIMUM("maximum"),
    MINIMUM("minimum");

    public final String id;

    public static GlintBlend fromId(String id)
    {
        for (GlintBlend blend : values())
        {
            if (blend.id.equals(id))
            {
                return blend;
            }
        }

        return VANILLA;
    }

    GlintBlend(String id)
    {
        this.id = id;
    }
}
