package mchorse.bbs_mod.effects.color.render.iris;

import mchorse.bbs_mod.graphics.uniform.BBSUniforms;

import net.irisshaders.iris.pipeline.transform.PatchShaderType;

import org.slf4j.LoggerFactory;

import java.util.EnumMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How the glint program of a shader pack (the one Iris names {@code glint}) is made to cut the texels a model leaves transparent. The program of the pack has no mask by alpha: it
 * multiplies the glint image by a color and discards by the alpha of the result, and the only coordinate of the model it receives is {@code iris_UV0}, which {@code iris_TextureMat}
 * turns into the one of the glint image. The patch carries {@code iris_UV0} to the fragment shader (as {@code bbsTexel}, the texel of the texture of the model in the UV mapping) and
 * discards there where the texture bound to {@code bbsMask} is transparent, only while {@code bbsMaskOn} is not 0 (it is 0 unless a draw of ours sets it, see
 * {@link mchorse.bbs_mod.effects.glint.render.GlintAlphaMask}). Recognition is by structure: the vertex line that makes {@code texCoord} from {@code iris_UV0} and a
 * fragment {@code main}; a program that does not have them is not touched. See {@code docs/architecture/shader-pack-patches.md} for the program of the packs that were seen.
 */
public final class GlintAlphaMaskAdapter
{
    /** The line of the vertex shader that makes the coordinate of the glint image from the one of the model. */
    private static final Pattern TEX_COORD = Pattern.compile("(?m)^[^\\n]*\\btexCoord\\s*=\\s*\\(\\s*(?:iris_TextureMat|iris_transforms\\s*\\.\\s*TextureMat)\\s*\\*\\s*vec4\\(\\s*iris_UV0\\b[^\\n]*$");
    /** The sample of the glint image in the fragment shader of the pack. */
    private static final Pattern SAMPLE = Pattern.compile("texture\\(\\s*tex\\s*,\\s*texCoord\\s*\\)");
    private static final Pattern MAIN = Pattern.compile("void\\s+main\\s*\\(\\s*\\)\\s*\\{");

    private GlintAlphaMaskAdapter()
    {}

    /** @return the sources with the mask, or the ones it was given when the program is not recognized */
    public static Map<PatchShaderType, String> patch(String name, Map<PatchShaderType, String> sources)
    {
        if (sources == null || sources.get(PatchShaderType.VERTEX) == null || sources.get(PatchShaderType.FRAGMENT) == null
            || sources.get(PatchShaderType.GEOMETRY) != null || sources.get(PatchShaderType.TESS_CONTROL) != null || sources.get(PatchShaderType.TESS_EVAL) != null)
        {
            return sources;
        }

        String vertex = vertex(sources.get(PatchShaderType.VERTEX));
        String fragment = fragment(sources.get(PatchShaderType.FRAGMENT));

        if (vertex == null || fragment == null)
        {
            LoggerFactory.getLogger("BBS/GlintMask").info("Mask by alpha unavailable for the program {}: not recognized", name);

            return sources;
        }

        Map<PatchShaderType, String> result = new EnumMap<>(sources);

        result.put(PatchShaderType.VERTEX, vertex);
        result.put(PatchShaderType.FRAGMENT, fragment);
        LoggerFactory.getLogger("BBS/GlintMask").info("Mask by alpha applied to the program {}", name);

        return result;
    }

    /**
     * @return the vertex shader that carries the texel of the model and the position in the space of the form, or {@code null} when it is not the program that was expected
     */
    public static String vertex(String source)
    {
        Matcher line = TEX_COORD.matcher(source);
        Matcher main = MAIN.matcher(source);

        if (!line.find() || !main.find() || source.contains("bbsTexel") || line.start() < main.start() || !source.contains("iris_Position"))
        {
            return null;
        }

        /* The varyings go before main, and their values right after the line that makes texCoord (the end of the line is where the statement ends). The position in the space of the form is
         * for the Form mapping made by the fragment shader (see below): the matrix is the one that takes the position the draw writes back to the form */
        StringBuilder patched = new StringBuilder(source);

        String packBlock = source.contains("BBSPackEffects") ? "" : BBSUniforms.PACK_EFFECTS_GLSL;

        patched.insert(line.end(), "\nbbsTexel = iris_UV0;\nbbsFormPos = (bbsToForm * vec4(iris_Position, 1.0)).xyz;");
        patched.insert(main.start(), "out vec2 bbsTexel;\nout vec3 bbsFormPos;\n" + packBlock);

        return patched.toString();
    }

    /**
     * @return the fragment shader that discards the transparent texels while the mask is on and, while the Form mapping is on, reads the glint image at the position of the fragment in the space
     *         of the form projected on the plane of its face (the plane of the dominant axis of the normal, which the derivatives of the position give; two units of the pattern for
     *         a block, as the Form mapping of the mod has it), or {@code null} when it is not the program that was expected
     */
    public static String fragment(String source)
    {
        Matcher main = MAIN.matcher(source);
        Matcher sample = SAMPLE.matcher(source);

        if (!main.find() || !sample.find() || sample.find() || source.contains("bbsMask"))
        {
            return null;
        }

        sample.reset();
        sample.find();

        StringBuilder patched = new StringBuilder(source);

        /* The derivatives are taken first, where every fragment runs them (after a discard they are not defined) */
        /* From the end of the text to its start, so the positions that were found stay right */
        patched.replace(sample.start(), sample.end(), "texture(tex, bbsCoord)");
        patched.insert(main.end(), "\nvec2 bbsCoord = bbsGlintCoord(texCoord);\nif (bbsMaskOn != 0 && texture(bbsMask, bbsTexel).a < 0.1) { discard; }"
            + "\nif (bbsUseMask != 0 && texelFetch(bbsBodyMask, ivec2(gl_FragCoord.xy), 0).a > 0.01) { discard; }");

        /* The silhouette of the body: the fragments it covers are discarded while bbsUseMask is on (the glint over the outline of a translucent form, where the faces of the outline that must stay hidden
         * have no glint either); the same uniforms the entity programs have, so one scope (PackBodyMask) sets them */
        boolean transformsBlock = source.contains("iris_transforms");
        String textureMatrix = transformsBlock ? "iris_transforms.TextureMat" : "iris_TextureMat";
        String packBlock = source.contains("BBSPackEffects") ? "" : BBSUniforms.PACK_EFFECTS_GLSL;
        String declarations = "in vec2 bbsTexel;\nin vec3 bbsFormPos;\n" + packBlock + "uniform sampler2D bbsMask;\nuniform sampler2D bbsBodyMask;\n"
            + (transformsBlock || source.contains("uniform mat4 iris_TextureMat") ? "" : "uniform mat4 iris_TextureMat;\n")
            + "vec2 bbsGlintCoord(vec2 coord)\n{\nif (bbsFormOn == 0) { return coord; }\n"
            + "vec3 n = abs(cross(dFdx(bbsFormPos), dFdy(bbsFormPos)));\n"
            + "vec2 plane = (n.x >= n.y && n.x >= n.z) ? bbsFormPos.yz : (n.y >= n.z ? bbsFormPos.xz : bbsFormPos.xy);\n"
            + "return (" + textureMatrix + " * vec4(plane * 2.0, 0.0, 1.0)).xy;\n}\n\n";

        patched.insert(main.start(), declarations);

        return patched.toString();
    }
}
