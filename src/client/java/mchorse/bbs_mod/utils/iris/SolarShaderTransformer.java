package mchorse.bbs_mod.utils.iris;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import io.github.douira.glsl_transformer.ast.node.expression.unary.FunctionCallExpression;
import io.github.douira.glsl_transformer.ast.print.ASTPrinter;
import io.github.douira.glsl_transformer.ast.transform.ASTInjectionPoint;
import io.github.douira.glsl_transformer.ast.transform.SingleASTTransformer;

/** Rotates pack-generated celestial vectors before they enter view space. */
public final class SolarShaderTransformer
{
    public static String transform(String source)
    {
        if (!source.contains("sunRotationData") || source.contains("bbsRotateCelestial")) return source;
        SingleASTTransformer<?> parser = new SingleASTTransformer<>();
        parser.setTransformation((unit, root) ->
        {
            List<FunctionCallExpression> candidates = root.nodeIndex.getStream(FunctionCallExpression.class)
                .filter(call -> call.getParameters().size() == 2)
                .filter(call ->
                {
                    String expression = ASTPrinter.printSimple(call);
                    return expression.startsWith("vec4(") && expression.contains("sunRotationData");
                }).toList();
            if (candidates.isEmpty()) return;
            for (FunctionCallExpression call : candidates)
            {
                root.replaceExpressions(parser, Stream.of(call), "bbsRotateCelestial(" + ASTPrinter.printSimple(call) + ")");
            }
            unit.injectNodes(ASTInjectionPoint.BEFORE_DECLARATIONS, new ArrayList<>(parser.parseTranslationUnit(root, """
                uniform float bbsCelestialYaw;
                vec4 bbsRotateCelestial(vec4 value) {
                    float angle = radians(bbsCelestialYaw);
                    float c = cos(angle);
                    float s = sin(angle);
                    return vec4(c * value.x + s * value.z, value.y, -s * value.x + c * value.z, value.w);
                }
                """).getChildren()));
        });
        String patched = parser.transform(source);

        return patched.contains("bbsRotateCelestial") ? patched : source;
    }

    private SolarShaderTransformer()
    {}
}
