package mchorse.bbs_mod.modifiers.color;

/**
 * How many effects the colour shader runs and how many masks each one may have. They are the sizes of the uniform arrays
 * the shader is compiled with, so they come from the setting {@code color_effect_limit} at the time the shaders load, and
 * are held back by what the graphics card can take: the arrays are {@code effects x masks} matrices, shapes, extents and
 * operations. The effects that redraw the form (glow, luminous paint) have no limit. Pure Java.
 *
 * @param shaderEffects  effects of the shader (tint, paint, grade) per form
 * @param masksPerEffect masks each effect may have
 */
public record ColorLimits(int shaderEffects, int masksPerEffect)
{
    /** The least the setting can be, and what the shaders had before it existed. */
    public static final int MINIMUM = 4;
    public static final int MAXIMUM = 16;

    /** Four-component uniforms the rest of the fragment shaders use, kept out of the budget of the mask arrays. */
    private static final int RESERVED_VECTORS = 256;

    /** Four-component uniforms one mask takes: its matrix (4), its shape, its half extents and its operation. */
    private static final int VECTORS_PER_MASK = 7;

    public static final ColorLimits DEFAULT = new ColorLimits(MINIMUM, MINIMUM);

    /** The sizes the shaders loaded now were compiled with: a mirror of the state of the compiled programs, not a setting. */
    private static volatile ColorLimits compiled = DEFAULT;

    /** @return the sizes the shaders loaded now were compiled with */
    public static ColorLimits compiled()
    {
        return compiled;
    }

    /** Records the sizes a load of the shaders is about to compile with. */
    public static void compile(ColorLimits limits)
    {
        compiled = limits;
    }

    /**
     * @param requested         the value of the setting
     * @param uniformComponents {@code GL_MAX_FRAGMENT_UNIFORM_COMPONENTS} of the card
     * @return the limits the shader is compiled with: the requested value, at least {@link #MINIMUM}, and no more than
     *         the arrays can hold in the uniform space of the card
     */
    public static ColorLimits of(int requested, int uniformComponents)
    {
        int wanted = Math.max(MINIMUM, Math.min(MAXIMUM, requested));
        int budget = Math.max(0, uniformComponents / 4 - RESERVED_VECTORS);
        int supported = (int) Math.floor(Math.sqrt(budget / (double) VECTORS_PER_MASK));
        int limit = Math.max(MINIMUM, Math.min(wanted, supported));

        return new ColorLimits(limit, limit);
    }

    /**
     * Writes the sizes into the source of the shader include that declares the arrays ({@code bbs_color_mask.glsl}).
     */
    public String patch(String source)
    {
        return source
            .replace("const int BBS_FX = 4;", "const int BBS_FX = " + this.shaderEffects + ";")
            .replace("const int BBS_FX_MASKS = 4;", "const int BBS_FX_MASKS = " + this.masksPerEffect + ";")
            .replace("const int BBS_FX = BBS_FX_DEF;", "const int BBS_FX = " + this.shaderEffects + ";")
            .replace("const int BBS_FX_MASKS = BBS_FX_MASKS_DEF;", "const int BBS_FX_MASKS = " + this.masksPerEffect + ";");
    }
}
