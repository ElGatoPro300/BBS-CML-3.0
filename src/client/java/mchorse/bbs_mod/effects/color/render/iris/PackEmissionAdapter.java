package mchorse.bbs_mod.effects.color.render.iris;

import java.util.List;
import java.util.stream.Stream;

import io.github.douira.glsl_transformer.ast.node.expression.Expression;
import io.github.douira.glsl_transformer.ast.node.expression.ReferenceExpression;
import io.github.douira.glsl_transformer.ast.node.expression.unary.FunctionCallExpression;
import io.github.douira.glsl_transformer.ast.query.Root;
import io.github.douira.glsl_transformer.ast.transform.SingleASTTransformer;

/**
 * How the entity fragment shader of one family of shader packs is made to take the emission boost of the outline: it finds, by
 * structure, the {@code emission} that the program gives to its lighting and raises it by the uniform {@code bbsEmission} (0 unless a draw
 * of ours sets it), which makes the pack bloom what is drawn, in the color it has. A pack is one adapter in {@link #ALL}; a program that
 * no adapter recognizes is not touched. Adding a pack is adding an entry.
 */
public interface PackEmissionAdapter
{
    /** The adapters, tried in order; the first one that recognizes the program is the one applied. */
    List<PackEmissionAdapter> ALL = List.of(new Complementary());

    /** The name of the family of packs, for the log. */
    String name();

    /**
     * Rewrites the program if it is recognized.
     *
     * @return whether the program was rewritten, in which case {@code uniform float bbsEmission;} has to be declared
     */
    boolean apply(SingleASTTransformer<?> parser, Root root);

    /**
     * Complementary Reimagined (r5.8.1, the r5.9 family): the entity program calls {@code DoLighting(..., emission, ...)} (the {@code emission} is the last parameter in Complementary itself and is followed by more in Euphoria Patches), and the lighting
     * adds {@code pow2(emission)} to the diffuse light, which sends the pixel above 1 and makes the bloom of the pack.
     */
    final class Complementary implements PackEmissionAdapter
    {
        @Override
        public String name()
        {
            return "Complementary";
        }

        @Override
        public boolean apply(SingleASTTransformer<?> parser, Root root)
        {
            List<FunctionCallExpression> calls = root.nodeIndex.getStream(FunctionCallExpression.class)
                .filter((call) -> call.getFunctionName() != null && call.getFunctionName().getName().equals("DoLighting")
                    && emissionOf(call).size() == 1)
                .toList();

            if (calls.size() != 1)
            {
                return false;
            }

            root.replaceExpressions(parser, Stream.of(emissionOf(calls.getFirst()).getFirst()), "(emission + bbsEmission)");

            return true;
        }

        /** The parameters of the call that are the variable {@code emission}, wherever they are: Euphoria Patches adds parameters after it, so it is no longer the last. */
        private static List<Expression> emissionOf(FunctionCallExpression call)
        {
            return call.getParameters().stream().filter(Complementary::isEmission).toList();
        }

        private static boolean isEmission(Expression expression)
        {
            return expression instanceof ReferenceExpression reference && reference.getIdentifier().getName().equals("emission");
        }
    }
}
