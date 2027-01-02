package mchorse.bbs_mod.rendering.shadow;

/** How the programs of a shader pack are told {@link ShadowDitherSource#UNIFORM}. */
final class ShadowDitherUniform
{
    static final String DECLARATION = "uniform float " + ShadowDitherSource.UNIFORM + ";\n";

    private ShadowDitherUniform()
    {}

    static boolean isDeclared(String source)
    {
        return source.contains(ShadowDitherSource.UNIFORM);
    }
}
