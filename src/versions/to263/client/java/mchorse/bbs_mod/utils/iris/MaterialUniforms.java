package mchorse.bbs_mod.utils.iris;

import java.util.ArrayList;

import io.github.douira.glsl_transformer.ast.node.TranslationUnit;
import io.github.douira.glsl_transformer.ast.query.Root;
import io.github.douira.glsl_transformer.ast.transform.ASTInjectionPoint;
import io.github.douira.glsl_transformer.ast.transform.SingleASTTransformer;

/** How the programs of a shader pack are told the intensity of a material. */
final class MaterialUniforms
{
    /** Whether the material of what is drawn has one, as GLSL. */
    static final String ACTIVE = "bbsMaterialActive";

    private MaterialUniforms()
    {}

    /** Adds the functions that use it, and what it is declared with. */
    static void inject(SingleASTTransformer<?> parser, TranslationUnit unit, Root root, String functions)
    {
        String declarations = "uniform bool bbsMaterialActive;\nuniform vec2 bbsMaterialIntensity;\n";

        unit.injectNodes(ASTInjectionPoint.BEFORE_DECLARATIONS, new ArrayList<>(parser.parseTranslationUnit(root, declarations + functions).getChildren()));
    }
}
