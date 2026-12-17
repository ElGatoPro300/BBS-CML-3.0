package mchorse.bbs_mod.effects.color.render.iris;

import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.modifiers.color.ColorLimits;

import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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

    /**
     * The program of the text layers of a pack: only the emission boost (it has no albedo declaration of the entity kind, and the effects that need one are not
     * drawn with it).
     *
     * @return the fragment, rewritten, or the same one when no adapter recognizes it
     */
    public static String emissionOnly(String fragment)
    {
        SingleASTTransformer<?> parser = new SingleASTTransformer<>();
        boolean[] applied = {false};

        parser.setTransformation((unit, root) ->
        {
            if (root.identifierIndex.has("bbsEmission"))
            {
                return;
            }

            for (PackEmissionAdapter adapter : PackEmissionAdapter.ALL)
            {
                if (adapter.apply(parser, root))
                {
                    applied[0] = true;
                    LoggerFactory.getLogger("BBS/ColorMask").info("Emission boost applied to the text program ({})", adapter.name());

                    if (!root.identifierIndex.has("BBSPackEffects"))
                    {
                        unit.injectNodes(ASTInjectionPoint.BEFORE_DECLARATIONS, new ArrayList<>(parser.parseTranslationUnit(root, "\n" + BBSUniforms.PACK_EFFECTS_GLSL).getChildren()));
                    }

                    break;
                }
            }
        });

        String patched = parser.transform(fragment);

        return applied[0] ? patched : fragment;
    }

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

    /**
     * The same patch for the program of the text layers: the effects act on the whole color of the glyphs (the sample times the color of the text), as the own program of the text
     * does, and not on the sample alone, which is white and which a grade, a hue or a saturation cannot change.
     */
    public static Sources transformText(String vertex, String fragment) throws IOException
    {
        try
        {
            return transform(vertex, fragment, false, true);
        }
        catch (IllegalArgumentException unrecognizedColorLayout)
        {
            return transform(vertex, fragment, true, true);
        }
    }

    public static Sources transform(String vertex, String fragment, boolean albedoLayout) throws IOException
    {
        return transform(vertex, fragment, albedoLayout, false);
    }

    private static Sources transform(String vertex, String fragment, boolean albedoLayout, boolean wholeColor) throws IOException
    {
        SingleASTTransformer<?> fragmentParser = new SingleASTTransformer<>();
        String helpers = read("bbs_color_adjustments.glsl") + "\n" + read("bbs_surface_color.glsl")
            + "\n" + ColorLimits.compiled().patch(read("bbs_color_mask.glsl"));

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
            String whole = ASTPrinter.printSimple(initializer.getExpression());

            /* The effects run on the sample (before the color of the vertices, which carries the light of the form), or, while bbsFxLate is on (the outline of a form, whose color is the
             * color of the vertices), on the whole color: the same order as the program of BBS has them, so a paint, an add or a replace on the outline gives the same color with a pack */
            if (wholeColor || whole.equals(original) || !whole.contains(original))
            {
                root.replaceExpressions(fragmentParser, Stream.of(call), "bbsApplyColorMask(" + original + ")");
            }
            else
            {
                root.replaceExpressions(fragmentParser, Stream.of(initializer.getExpression()), "(bbsFxLate != 0 ? bbsApplyColorMask(" + whole + ") : " + whole.replace(original, "bbsApplyColorMask(" + original + ")") + ")");
            }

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

            /* The emission of the lighting is raised by a uniform of ours, which the draw of the outline sets: the pack blooms it */
            for (PackEmissionAdapter adapter : PackEmissionAdapter.ALL)
            {
                if (adapter.apply(fragmentParser, root))
                {
                    LoggerFactory.getLogger("BBS/ColorMask").info("Emission boost applied to an entity program ({})", adapter.name());

                    break;
                }
            }

            /* The silhouette of the body, which a draw of ours turns on (a translucent form that leaves its outline hidden where the body is): the
             * fragments it covers are left out. Off (0) it does nothing */
            String packBlock = root.identifierIndex.has("BBSPackEffects") ? "" : "\n" + BBSUniforms.PACK_EFFECTS_GLSL;
            String mask = packBlock + "\nuniform sampler2D bbsBodyMask;\n";

            unit.injectNodes(ASTInjectionPoint.BEFORE_DECLARATIONS,
                new ArrayList<>(fragmentParser.parseTranslationUnit(root, helpers + mask).getChildren()));
            unit.prependMainFunctionBody(fragmentParser, "if (bbsUseMask != 0 && texelFetch(bbsBodyMask, ivec2(gl_FragCoord.xy), 0).a > 0.01) { discard; }");
        });

        String patchedFragment = fragmentParser.transform(fragment);

        if (wholeColor)
        {
            patchedFragment = afterVertexColor(patchedFragment);
        }
        else
        {
            patchedFragment = lateVertexColor(patchedFragment);
        }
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

    /**
     * The declaration of the color as the (patched) sample followed by a statement that multiplies it by the color of the vertices: {@code color = fx(sample); color *= glColor;}.
     * The sample is a plain run of characters without a semicolon (a call has none): an alternation inside a lazy loop recurses once per character and overflows the stack on a long pack program.
     */
    private static final Pattern SAMPLE_THEN_VERTEX_COLOR = Pattern.compile("\\b(color|albedo)(\\s*=\\s*)bbsApplyColorMask\\(([^;]*)\\)(\\s*;\\s*)\\1\\s*\\*=\\s*([^;]+);");

    /**
     * For the program of the text, whose texture is white and whose color is the one of the vertices: the effects go after the multiplication, on the color of the glyphs
     * ({@code color = sample; color = fx(color * glColor);}), and not on the sample alone, which a grade cannot change. A fragment that has no such pair keeps the effect on
     * the sample.
     */
    static String afterVertexColor(String fragment)
    {
        Matcher matcher = SAMPLE_THEN_VERTEX_COLOR.matcher(fragment);

        if (!matcher.find())
        {
            return fragment;
        }

        String name = matcher.group(1);

        return fragment.substring(0, matcher.start()) + name + matcher.group(2) + matcher.group(3) + matcher.group(4) + name + " = bbsApplyColorMask(" + name + " * (" + matcher.group(5).trim() + "));"
            + fragment.substring(matcher.end());
    }

    /**
     * For the program of an entity: where the sample is followed by a statement that multiplies it by the color of the vertices ({@code color = fx(sample); color *= glColor;}), the effect also
     * runs after that multiplication while {@code bbsFxLate} is on, and not on the sample: the outline of a form, whose color is the one of the vertices, gets the effects on its color as
     * the program of BBS does. Off (the body of a form) it is what it was. A fragment with no such pair keeps the effect on the sample .
     */
    static String lateVertexColor(String fragment)
    {
        Matcher matcher = SAMPLE_THEN_VERTEX_COLOR.matcher(fragment);

        if (!matcher.find())
        {
            return fragment;
        }

        String name = matcher.group(1);
        String sample = matcher.group(3);

        return fragment.substring(0, matcher.start()) + name + matcher.group(2) + "(bbsFxLate != 0 ? " + sample + " : bbsApplyColorMask(" + sample + "))" + matcher.group(4) + name + " *= " + matcher.group(5).trim() + ";"
            + " if (bbsFxLate != 0) { " + name + " = bbsApplyColorMask(" + name + "); }" + fragment.substring(matcher.end());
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
                .map((line) -> line.replace("layout(location = 0) in ", "in ")
                    .replace("const int BBS_FX = BBS_FX_DEF;", "const int BBS_FX = 4;")
                    .replace("const int BBS_FX_MASKS = BBS_FX_MASKS_DEF;", "const int BBS_FX_MASKS = 4;"))
                .collect(Collectors.joining("\n"));
        }
    }

    private ColorMaskShaderTransformer()
    {}
}
