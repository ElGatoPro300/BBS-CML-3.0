package mchorse.bbs_mod.effects.color.render.iris;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.douira.glsl_transformer.ast.node.declaration.DeclarationMember;
import io.github.douira.glsl_transformer.ast.node.declaration.InterfaceBlockDeclaration;
import io.github.douira.glsl_transformer.ast.node.expression.ReferenceExpression;
import io.github.douira.glsl_transformer.ast.node.expression.binary.AssignmentExpression;
import io.github.douira.glsl_transformer.ast.node.expression.unary.FunctionCallExpression;
import io.github.douira.glsl_transformer.ast.node.type.initializer.ExpressionInitializer;
import io.github.douira.glsl_transformer.ast.print.ASTPrinter;
import io.github.douira.glsl_transformer.ast.transform.ASTInjectionPoint;
import io.github.douira.glsl_transformer.ast.transform.SingleASTTransformer;

/** Recognizes entity albedo declarations by structure, never arbitrary texture reads. */
public final class ColorMaskShaderTransformer
{
    public record Sources(String vertex, String fragment)
    {}

    public static Sources transform(String vertex, String fragment) throws IOException
    {
        try
        {
            return transform(vertex, fragment, false);
        }
        catch (IllegalArgumentException unrecognizedColorLayout)
        {
            return transform(vertex, fragment, true);
        }
    }

    public static Sources transform(String vertex, String fragment, boolean albedoLayout) throws IOException
    {
        SingleASTTransformer<?> fragmentParser = new SingleASTTransformer<>();
        String helpers = read("bbs_color_adjustments.glsl") + "\n" + read("bbs_surface_color.glsl")
            + "\n" + read("bbs_color_mask.glsl");

        fragmentParser.setTransformation((unit, root) ->
        {
            if (root.identifierIndex.has("bbsColorMaskEnabled"))
            {
                throw new IllegalArgumentException("Color mask namespace already present");
            }

            List<DeclarationMember> candidates = root.nodeIndex.getStream(DeclarationMember.class)
                .filter(member -> member.getName().getName().equals(albedoLayout ? "albedo" : "color")
                    && member.hasAncestor(unit.getOneMainDefinitionBody())).toList();

            if (candidates.size() != 1
                || !(candidates.getFirst().getInitializer() instanceof ExpressionInitializer initializer)
                || initializer.getExpression() == null)
            {
                throw new IllegalArgumentException("Unrecognized entity albedo expression");
            }

            List<FunctionCallExpression> samples = root.nodeIndex.getStream(FunctionCallExpression.class)
                .filter(sample -> sample.hasAncestor(candidates.getFirst()) && isAlbedoSample(sample, albedoLayout, false)).toList();
            if (samples.size() != 1) throw new IllegalArgumentException("Ambiguous entity albedo sample");
            FunctionCallExpression call = samples.getFirst();

            String original = ASTPrinter.printSimple(call);

            root.replaceExpressions(fragmentParser, Stream.of(call), "bbsApplyColorMask(" + original + ")");

            /* POM can replace albedo in GetCustomMaterials; preserve its gradient sampling. */
            List<FunctionCallExpression> parallax = root.nodeIndex.getStream(FunctionCallExpression.class)
                .filter(sample -> isAlbedoSample(sample, albedoLayout, true)
                    && root.nodeIndex.getStream(AssignmentExpression.class).anyMatch(assignment ->
                        sample.hasAncestor(assignment) && assignment.getLeft() instanceof ReferenceExpression destination
                            && destination.getIdentifier().getName().equals(albedoLayout ? "albedo" : "color"))).toList();

            for (FunctionCallExpression sample : parallax)
            {
                root.replaceExpressions(fragmentParser, Stream.of(sample), "bbsApplyColorMask(" + ASTPrinter.printSimple(sample) + ")");
            }
            unit.injectNodes(ASTInjectionPoint.BEFORE_DECLARATIONS,
                new ArrayList<>(fragmentParser.parseTranslationUnit(root, helpers).getChildren()));
        });

        String patchedFragment = fragmentParser.transform(fragment);
        SingleASTTransformer<?> vertexParser = new SingleASTTransformer<>();

        vertexParser.setTransformation((unit, root) ->
        {
            String modelView = "iris_ModelViewMat";
            String position = "iris_Position";
            boolean dynamicTransforms = root.nodeIndex.getStream(InterfaceBlockDeclaration.class)
                .anyMatch(block -> block.getBlockName().getName().equals("iris_DynamicTransforms")
                    && block.getVariableName() != null && block.getVariableName().getName().equals("iris_transforms"));

            if (dynamicTransforms && root.identifierIndex.has("ModelViewMat"))
            {
                modelView = "iris_transforms.ModelViewMat";

                /* Iris applies chunk offsets only to programs that request them. */
                if (root.identifierIndex.has("_iris_internal_translate") && root.identifierIndex.has("ModelOffset"))
                {
                    position = "(iris_Position + iris_transforms.ModelOffset)";
                }
            }
            else if (!root.identifierIndex.has("iris_ModelViewMat"))
            {
                throw new IllegalArgumentException("Unrecognized entity coordinate contract");
            }

            if (!root.identifierIndex.has("iris_Position"))
            {
                throw new IllegalArgumentException("Unrecognized entity coordinate contract");
            }

            unit.parseAndInjectNode(vertexParser, ASTInjectionPoint.BEFORE_DECLARATIONS, "out vec3 bbsColorViewPosition;");
            unit.prependMainFunctionBody(vertexParser, "bbsColorViewPosition = (" + modelView + " * vec4(" + position + ", 1.0)).xyz;");
        });

        return new Sources(vertexParser.transform(vertex), patchedFragment);
    }

    private static boolean isAlbedoSample(FunctionCallExpression sample, boolean albedoLayout, boolean gradient)
    {
        if (sample.getFunctionName() == null || sample.getParameters().size() != (gradient ? 4 : 2)
            || !sample.getFunctionName().getName().equals(gradient ? "textureGrad" : "texture")
            || !(sample.getParameters().getFirst() instanceof ReferenceExpression sampler)) return false;
        String name = sampler.getIdentifier().getName();
        boolean supportedSampler = albedoLayout ? name.equals("gtexture") || name.equals("texture") : name.equals("tex");
        return supportedSampler && (gradient || sample.getParameters().get(1) instanceof ReferenceExpression uv
            && uv.getIdentifier().getName().equals("texCoord"));
    }

    private static String read(String file) throws IOException
    {
        try (InputStream stream = ColorMaskShaderTransformer.class.getResourceAsStream("/assets/bbs/shaders/include/" + file))
        {
            if (stream == null)
            {
                throw new IOException("Missing color shader include: " + file);
            }

            /* The includes target pipeline shaders (26.3): drop their preprocessor guards and the
             * explicit interface location, which shader pack programs don't enable. */
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8).lines()
                .filter((line) -> !line.startsWith("#"))
                .map((line) -> line.replace("layout(location = 0) in ", "in "))
                .collect(Collectors.joining("\n"));
        }
    }

    private ColorMaskShaderTransformer()
    {}
}
