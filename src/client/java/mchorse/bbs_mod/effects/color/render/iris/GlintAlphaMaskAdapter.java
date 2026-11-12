package mchorse.bbs_mod.effects.color.render.iris;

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
    private static final Pattern TEX_COORD = Pattern.compile("(?m)^[^\\n]*\\btexCoord\\s*=\\s*\\(\\s*iris_TextureMat\\s*\\*\\s*vec4\\(\\s*iris_UV0\\b[^\\n]*$");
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

    /** @return the vertex shader that carries the texel of the model, or {@code null} when it is not the program that was expected */
    public static String vertex(String source)
    {
        Matcher line = TEX_COORD.matcher(source);
        Matcher main = MAIN.matcher(source);

        if (!line.find() || !main.find() || source.contains("bbsTexel") || line.start() < main.start())
        {
            return null;
        }

        /* The varying goes before main, and its value right after the line that makes texCoord (the end of the line is where the statement ends) */
        StringBuilder patched = new StringBuilder(source);

        patched.insert(line.end(), "\nbbsTexel = iris_UV0;");
        patched.insert(main.start(), "out vec2 bbsTexel;\n");

        return patched.toString();
    }

    /** @return the fragment shader that discards the transparent texels while the mask is on, or {@code null} when it is not the program that was expected */
    public static String fragment(String source)
    {
        Matcher main = MAIN.matcher(source);

        if (!main.find() || !source.contains("texCoord") || source.contains("bbsMask"))
        {
            return null;
        }

        StringBuilder patched = new StringBuilder(source);

        patched.insert(main.end(), "\nif (bbsMaskOn != 0 && texture(bbsMask, bbsTexel).a < 0.1) { discard; }");
        patched.insert(main.start(), "in vec2 bbsTexel;\nuniform sampler2D bbsMask;\nuniform int bbsMaskOn;\n");

        return patched.toString();
    }
}
