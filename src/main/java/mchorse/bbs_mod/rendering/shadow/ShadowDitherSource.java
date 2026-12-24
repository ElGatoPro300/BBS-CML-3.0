package mchorse.bbs_mod.rendering.shadow;

/**
 * GLSL text shared by the shader pack shadow patches: the uniform that tells a
 * shadow program the fragment comes from a BBS form, and the Bayer 4x4 ordered
 * dither that makes a translucent form cast a gradual shadow instead of an
 * all-or-nothing one. Pure Java.
 */
public final class ShadowDitherSource
{
    /** Set to 1 by the client while a BBS form is drawn into the shadow map, 0 otherwise. */
    public static final String UNIFORM = "bbs_is_shadow_form";
    /** Marks a program that already has the dither, so patching twice is a no-op. */
    public static final String MARKER = "BBS_SHADOW_CASTER_DITHER";
    /** The varying a vertex stage uses to hand the vertex alpha to the fragment stage (packs that do not pass it). */
    public static final String VARYING = "bbs_gl_color_a";

    private ShadowDitherSource()
    {}

    /** Whether the source was already patched by any of the shadow patches. */
    public static boolean isPatched(String source)
    {
        return source.contains(MARKER) || source.contains(VARYING + " = gl_Color.a");
    }

    /**
     * The discard block: a fragment of a BBS caster below the Bayer threshold of its pixel is dropped.
     *
     * @param alphaExpr the GLSL expression of the form opacity at that point of the pack shader
     * @param indent    the indentation the pack source uses
     */
    public static String block(String alphaExpr, String indent)
    {
        return indent + "/* " + MARKER + " */\n"
            + indent + "if (" + UNIFORM + " > 0.5 && " + alphaExpr + " < 0.999) {\n"
            + indent + "    const float bbsBayer4x4[16] = float[16](\n"
            + indent + "        0.0625, 0.5625, 0.1875, 0.6875,\n"
            + indent + "        0.8125, 0.3125, 0.9375, 0.4375,\n"
            + indent + "        0.2500, 0.7500, 0.1250, 0.6250,\n"
            + indent + "        1.0000, 0.5000, 0.8750, 0.3750\n"
            + indent + "    );\n"
            + indent + "    ivec2 bbsCoord = ivec2(mod(gl_FragCoord.xy, 4.0));\n"
            + indent + "    if (" + alphaExpr + " < bbsBayer4x4[bbsCoord.y * 4 + bbsCoord.x]) discard;\n"
            + indent + "}\n";
    }

    /** Declares the {@code BBSPackEffects} std140 UBO right after the {@code #version} line (matches {@code BBSUniforms.PACK_EFFECTS}). */
    public static String withUniform(String source)
    {
        if (source.contains(UNIFORM) || source.contains("BBSPackEffects"))
        {
            return source;
        }

        String declaration = "layout(std140) uniform BBSPackEffects {\n"
            + "    mat4 bbsToForm;\n"
            + "    vec2 bbsMaterialIntensity;\n"
            + "    float bbsEmission;\n"
            + "    float " + UNIFORM + ";\n"
            + "    int bbsMaterialActive;\n"
            + "    int bbsUseMask;\n"
            + "    int bbsFxLate;\n"
            + "    int bbsMaskOn;\n"
            + "    int bbsFormOn;\n"
            + "    float bbsMaskedOpacity;\n"
            + "};\n";
        int version = source.indexOf("#version");

        if (version < 0)
        {
            return declaration + source;
        }

        int nextNewLine = source.indexOf('\n', version);

        if (nextNewLine < 0)
        {
            return source + "\n" + declaration;
        }

        return source.substring(0, nextNewLine + 1) + declaration + source.substring(nextNewLine + 1);
    }
}
