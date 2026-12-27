package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.effects.color.render.PackHoleMask;

import net.irisshaders.iris.pipeline.transform.PatchShaderType;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import io.github.douira.glsl_transformer.ast.transform.ASTInjectionPoint;
import io.github.douira.glsl_transformer.ast.transform.SingleASTTransformer;

/**
 * Puts the mask of the holes of a structure into the programs of a shader pack that can draw one, its shadow too. It recognizes nothing of the pack: it only adds to the start of the two
 * programs, and off (0) it does nothing.
 */
public final class HoleMaskShaderTransformer
{
    private static final List<String> NAMES = List.of("entities_", "block_entity", "be_translucent", "shadow_entities_cutout", "shadow_block");
    private static final String OVERLAY = "iris_UV1";
    private static final String SPOT = "bbsHoleSpot";

    private HoleMaskShaderTransformer()
    {}

    public static Map<PatchShaderType, String> patch(String name, Map<PatchShaderType, String> sources)
    {
        if (sources == null || name == null || NAMES.stream().noneMatch(name::startsWith) || !isPlain(sources))
        {
            return sources;
        }

        Map<PatchShaderType, String> patched = new EnumMap<>(sources);

        patched.put(PatchShaderType.VERTEX, vertex(sources.get(PatchShaderType.VERTEX)));
        patched.put(PatchShaderType.FRAGMENT, fragment(sources.get(PatchShaderType.FRAGMENT)));

        return patched;
    }

    /** What goes from the vertices to the pixels would be lost in a stage between them. */
    private static boolean isPlain(Map<PatchShaderType, String> sources)
    {
        return sources.get(PatchShaderType.VERTEX) != null && sources.get(PatchShaderType.FRAGMENT) != null
            && sources.get(PatchShaderType.GEOMETRY) == null && sources.get(PatchShaderType.TESS_CONTROL) == null && sources.get(PatchShaderType.TESS_EVAL) == null;
    }

    public static String vertex(String source)
    {
        SingleASTTransformer<?> parser = new SingleASTTransformer<>();

        parser.setTransformation((unit, root) ->
        {
            boolean declared = root.identifierIndex.has(OVERLAY);

            /* With no overlay of its own a structure has the one that changes nothing */
            root.replaceReferenceExpressions(parser, OVERLAY, "(" + PackHoleMask.UNIFORM + " != 0 ? ivec2(0, 10) : " + OVERLAY + ")");

            String declarations = "uniform int " + PackHoleMask.UNIFORM + ";\nout vec2 " + SPOT + ";\n" + (declared ? "" : "in ivec2 " + OVERLAY + ";\n");

            unit.injectNodes(ASTInjectionPoint.BEFORE_DECLARATIONS, new ArrayList<>(parser.parseTranslationUnit(root, declarations).getChildren()));
            unit.prependMainFunctionBody(parser, SPOT + " = vec2(" + OVERLAY + ") / 16.0;");
        });

        return parser.transform(source);
    }

    public static String fragment(String source)
    {
        SingleASTTransformer<?> parser = new SingleASTTransformer<>();

        parser.setTransformation((unit, root) ->
        {
            boolean shared = root.identifierIndex.has(PackHoleMask.SHARED_SAMPLER);
            String sampler = shared ? PackHoleMask.SHARED_SAMPLER : PackHoleMask.SAMPLER;
            String declarations = "uniform int " + PackHoleMask.UNIFORM + ";\nin vec2 " + SPOT + ";\n" + (shared ? "" : "uniform sampler2D " + sampler + ";\n");

            unit.injectNodes(ASTInjectionPoint.BEFORE_DECLARATIONS, new ArrayList<>(parser.parseTranslationUnit(root, declarations).getChildren()));
            unit.prependMainFunctionBody(parser, "if (" + PackHoleMask.UNIFORM + " != 0 && texelFetch(" + sampler + ", ivec2(" + SPOT + "), 0).r < 0.5) { discard; }");
        });

        return parser.transform(source);
    }
}
