package mchorse.bbs_mod.effects.color.render.iris;

import net.irisshaders.iris.pipeline.transform.PatchShaderType;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Structural shader integration; failed recognition leaves the original program untouched. */
public final class IrisColorMaskAdapter
{
    public static Map<PatchShaderType, String> patch(String name, Map<PatchShaderType, String> sources)
    {
        diagGlintMask(name, sources);

        if (sources != null && "text".equals(name) && sources.get(PatchShaderType.FRAGMENT) != null)
        {
            try
            {
                Map<PatchShaderType, String> result = new EnumMap<>(sources);

                /* The program of the text is the entity one with another vertex format: the same patch (the masks of the color effects and the emission), and
                 * when its albedo is not recognized, the emission alone */
                try
                {
                    if (sources.get(PatchShaderType.VERTEX) != null && sources.get(PatchShaderType.GEOMETRY) == null)
                    {
                        ColorMaskShaderTransformer.Sources patched = ColorMaskShaderTransformer.transformText(sources.get(PatchShaderType.VERTEX), sources.get(PatchShaderType.FRAGMENT));

                        result.put(PatchShaderType.VERTEX, patched.vertex());
                        result.put(PatchShaderType.FRAGMENT, patched.fragment());
                        LoggerFactory.getLogger("BBS/ColorMask").info("Color effects applied to the text program");

                        return result;
                    }
                }
                catch (IOException | RuntimeException unrecognized)
                {
                    LoggerFactory.getLogger("BBS/ColorMask").info("Color effects unavailable for the text program ({}): the emission alone", unrecognized.getMessage());
                }

                result.put(PatchShaderType.FRAGMENT, ColorMaskShaderTransformer.emissionOnly(sources.get(PatchShaderType.FRAGMENT)));

                return result;
            }
            catch (RuntimeException e)
            {
                LoggerFactory.getLogger("BBS/ColorMask").warn("Emission boost unavailable for {}: {}", name, e.getMessage());

                return sources;
            }
        }

        if (sources == null || name == null || !name.startsWith("entities_")
            || sources.get(PatchShaderType.VERTEX) == null || sources.get(PatchShaderType.FRAGMENT) == null
            || sources.get(PatchShaderType.GEOMETRY) != null || sources.get(PatchShaderType.TESS_CONTROL) != null
            || sources.get(PatchShaderType.TESS_EVAL) != null)
        {
            return sources;
        }

        try
        {
            ColorMaskShaderTransformer.Sources patched = ColorMaskShaderTransformer.transform(
                sources.get(PatchShaderType.VERTEX), sources.get(PatchShaderType.FRAGMENT));
            Map<PatchShaderType, String> result = new EnumMap<>(sources);

            result.put(PatchShaderType.VERTEX, patched.vertex());
            result.put(PatchShaderType.FRAGMENT, patched.fragment());

            return result;
        }
        catch (IOException | RuntimeException e)
        {
            LoggerFactory.getLogger("BBS/ColorMask").warn("Spatial color mask unavailable for {}: {}", name, e.getMessage());

            return sources;
        }
    }

    /* TEMP-DIAG glint-mask (GM0 of the blueprint): the programs Iris hands over, and the declarations of the ones that look like a glint (remove after GM0) */
    private static final Set<String> SEEN = new HashSet<>();

    private static void diagGlintMask(String name, Map<PatchShaderType, String> sources)
    {
        if (name == null || sources == null || !SEEN.add(name))
        {
            return;
        }

        Logger logger = LoggerFactory.getLogger("BBS/GlintMask");
        StringBuilder stages = new StringBuilder();

        for (Map.Entry<PatchShaderType, String> entry : sources.entrySet())
        {
            if (entry.getValue() != null)
            {
                stages.append(entry.getKey()).append(' ');
            }
        }

        logger.info("program seen: {} stages: {}", name, stages.toString().trim());

        if (!name.toLowerCase().contains("glint"))
        {
            return;
        }

        Pattern declaration = Pattern.compile("^\\s*(layout\\s*\\([^)]*\\)\\s*)?(in|out|uniform|attribute|varying|flat)\\b.*;");

        for (Map.Entry<PatchShaderType, String> entry : sources.entrySet())
        {
            if (entry.getValue() == null)
            {
                continue;
            }

            int shown = 0;

            for (String line : entry.getValue().split("\n"))
            {
                if (declaration.matcher(line).find() && shown++ < 120)
                {
                    logger.info("glint program {} {}: {}", name, entry.getKey(), line.trim());
                }
            }

            /* The lines that read the glint texture and the texture matrix, to see how the coordinate is made */
            for (String line : entry.getValue().split("\n"))
            {
                if ((line.contains("TextureMat") || line.contains("UV0") || line.contains("UV1") || line.contains("texture(") || line.contains("discard")) && shown++ < 200)
                {
                    logger.info("glint program {} {} uses: {}", name, entry.getKey(), line.trim());
                }
            }
        }
    }

    private IrisColorMaskAdapter()
    {}
}
