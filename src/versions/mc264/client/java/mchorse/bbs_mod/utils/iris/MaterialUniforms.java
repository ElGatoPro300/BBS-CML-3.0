package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.graphics.uniform.BBSUniforms;

import java.util.ArrayList;

import io.github.douira.glsl_transformer.ast.node.TranslationUnit;
import io.github.douira.glsl_transformer.ast.query.Root;
import io.github.douira.glsl_transformer.ast.transform.ASTInjectionPoint;
import io.github.douira.glsl_transformer.ast.transform.SingleASTTransformer;

/** How the programs of a shader pack are told the intensity of a material. */
final class MaterialUniforms
{
    /** Whether the material of what is drawn has one, as GLSL. */
    static final String ACTIVE = "bbsMaterialActive != 0";

    private MaterialUniforms()
    {}

    /** Adds the functions that use it, and what it is declared with. */
    static void inject(SingleASTTransformer<?> parser, TranslationUnit unit, Root root, String functions)
    {
        if (!root.identifierIndex.has("BBSPackEffects"))
        {
            unit.injectNodes(ASTInjectionPoint.BEFORE_DECLARATIONS, new ArrayList<>(parser.parseTranslationUnit(root, BBSUniforms.PACK_EFFECTS_GLSL).getChildren()));
        }

        unit.injectNodes(ASTInjectionPoint.BEFORE_FUNCTIONS, new ArrayList<>(parser.parseTranslationUnit(root, functions).getChildren()));
    }
}
