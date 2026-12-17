package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.graphics.uniform.BBSUniforms;

import net.irisshaders.iris.pipeline.transform.PatchShaderType;

import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import io.github.douira.glsl_transformer.ast.node.expression.ReferenceExpression;
import io.github.douira.glsl_transformer.ast.node.expression.unary.FunctionCallExpression;
import io.github.douira.glsl_transformer.ast.print.ASTPrinter;
import io.github.douira.glsl_transformer.ast.transform.ASTInjectionPoint;
import io.github.douira.glsl_transformer.ast.transform.SingleASTTransformer;

/** Wraps only normal/specular sampler reads; every other entity draw retains the original result. */
public final class MaterialShaderTransformer
{
    public static Map<PatchShaderType, String> patch(String name, Map<PatchShaderType, String> sources)
    {
        if (sources == null || name == null || !name.startsWith("entities_") || sources.get(PatchShaderType.FRAGMENT) == null) return sources;
        try
        {
            String fragment = transform(sources.get(PatchShaderType.FRAGMENT));
            Map<PatchShaderType, String> result = new EnumMap<>(sources);
            result.put(PatchShaderType.FRAGMENT, fragment);
            return result;
        }
        catch (RuntimeException exception)
        {
            LoggerFactory.getLogger("BBS/Materials").warn("Material intensity unavailable for {}: {}", name, exception.getMessage());
            return sources;
        }
    }

    public static String transform(String source)
    {
        SingleASTTransformer<?> parser = new SingleASTTransformer<>();
        parser.setTransformation((unit, root) ->
        {
            if (root.identifierIndex.has("bbsMaterialNormal")) return;
            List<FunctionCallExpression> calls = root.nodeIndex.getStream(FunctionCallExpression.class).filter(MaterialShaderTransformer::supported).toList();
            if (calls.isEmpty()) return;

            for (FunctionCallExpression call : calls)
            {
                String sampler = ((ReferenceExpression) call.getParameters().getFirst()).getIdentifier().getName();
                root.replaceExpressions(parser, Stream.of(call), (sampler.equals("normals") ? "bbsMaterialNormal(" : "bbsMaterialSpecular(") + ASTPrinter.printSimple(call) + ")");
            }

            if (!root.identifierIndex.has("BBSPackEffects"))
            {
                unit.injectNodes(ASTInjectionPoint.BEFORE_DECLARATIONS, new ArrayList<>(parser.parseTranslationUnit(root, BBSUniforms.PACK_EFFECTS_GLSL).getChildren()));
            }

            String helpers = """
                vec4 bbsMaterialNormal(vec4 value) {
                    if (bbsMaterialActive != 0) value.xy = mix(vec2(0.5), value.xy, bbsMaterialIntensity.x);
                    return value;
                }
                vec4 bbsMaterialSpecular(vec4 value) {
                    if (bbsMaterialActive != 0) value.rg = clamp(value.rg * bbsMaterialIntensity.y, 0.0, 1.0);
                    return value;
                }
                """;
            unit.injectNodes(ASTInjectionPoint.BEFORE_FUNCTIONS, new ArrayList<>(parser.parseTranslationUnit(root, helpers).getChildren()));
        });
        return parser.transform(source);
    }

    private static boolean supported(FunctionCallExpression call)
    {
        if (call.getFunctionName() == null || call.getParameters().isEmpty()
            || !List.of("texture", "texture2D", "textureGrad", "textureLod").contains(call.getFunctionName().getName())
            || !(call.getParameters().getFirst() instanceof ReferenceExpression sampler)) return false;
        return sampler.getIdentifier().getName().equals("normals") || sampler.getIdentifier().getName().equals("specular");
    }

    private MaterialShaderTransformer()
    {}
}
