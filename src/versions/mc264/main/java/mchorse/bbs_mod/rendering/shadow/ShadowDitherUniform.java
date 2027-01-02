package mchorse.bbs_mod.rendering.shadow;

/** How the programs of a shader pack are told {@link ShadowDitherSource#UNIFORM}. */
final class ShadowDitherUniform
{
    /** All that the mod tells to a pack goes in one block, here as in {@code BBSUniforms}: there are no uniforms out of them. */
    static final String DECLARATION = "layout(std140) uniform BBSPackEffects {\n"
        + "    mat4 bbsToForm;\n"
        + "    vec2 bbsMaterialIntensity;\n"
        + "    float bbsEmission;\n"
        + "    float " + ShadowDitherSource.UNIFORM + ";\n"
        + "    int bbsMaterialActive;\n"
        + "    int bbsUseMask;\n"
        + "    int bbsFxLate;\n"
        + "    int bbsMaskOn;\n"
        + "    int bbsFormOn;\n"
        + "    float bbsMaskedOpacity;\n"
        + "};\n";

    private ShadowDitherUniform()
    {}

    static boolean isDeclared(String source)
    {
        return source.contains(ShadowDitherSource.UNIFORM) || source.contains("BBSPackEffects");
    }
}
