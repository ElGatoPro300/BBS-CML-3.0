package mchorse.bbs_mod.utils.iris;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import io.github.douira.glsl_transformer.ast.node.expression.ReferenceExpression;
import io.github.douira.glsl_transformer.ast.node.expression.binary.MultiplicationExpression;
import io.github.douira.glsl_transformer.ast.node.expression.unary.FunctionCallExpression;
import io.github.douira.glsl_transformer.ast.print.ASTPrinter;
import io.github.douira.glsl_transformer.ast.query.Root;
import io.github.douira.glsl_transformer.ast.transform.ASTInjectionPoint;
import io.github.douira.glsl_transformer.ast.transform.SingleASTTransformer;

/** Rotates pack-generated celestial vectors before they enter view space. */
public final class SolarShaderTransformer
{
    public static String transform(String source)
    {
        if ((!source.contains("sunRotationData") && !source.contains("sunPathRotation")) || source.contains("bbsRotateCelestial")) return source;
        SingleASTTransformer<?> parser = new SingleASTTransformer<>();
        parser.setTransformation((unit, root) ->
        {
            List<FunctionCallExpression> candidates = root.nodeIndex.getStream(FunctionCallExpression.class)
                .filter(call -> call.getParameters().size() == 2)
                .filter(call ->
                {
                    String expression = ASTPrinter.printSimple(call);
                    return expression.startsWith("vec4(")
                        && (expression.contains("sunRotationData") || isExpandedSolarVector(call, root));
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

    private static boolean isExpandedSolarVector(FunctionCallExpression call, Root root)
    {
        if (!(call.getParent() instanceof MultiplicationExpression product) || product.getRight() != call
            || !(product.getLeft() instanceof ReferenceExpression matrix)
            || !matrix.getIdentifier().getName().equals("gbufferModelView"))
        {
            return false;
        }

        /* Macro expansion replaces the named rotation vector with its sine/cosine expression. */
        return Stream.of("sin", "cos").allMatch(function -> root.nodeIndex.getStream(FunctionCallExpression.class)
            .filter(trig -> trig.hasAncestor(call) && trig.getFunctionName() != null
                && trig.getFunctionName().getName().equals(function) && trig.getParameters().size() == 1)
            .anyMatch(trig -> root.nodeIndex.getStream(ReferenceExpression.class)
                .anyMatch(reference -> reference.hasAncestor(trig)
                    && reference.getIdentifier().getName().equals("sunPathRotation"))));
    }

    private SolarShaderTransformer()
    {}
}
