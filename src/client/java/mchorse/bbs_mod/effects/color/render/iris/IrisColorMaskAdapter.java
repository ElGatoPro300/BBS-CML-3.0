package mchorse.bbs_mod.effects.color.render.iris;

import net.irisshaders.iris.pipeline.transform.PatchShaderType;

import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;

/** Structural shader integration; failed recognition leaves the original program untouched. */
public final class IrisColorMaskAdapter
{
    public static Map<PatchShaderType, String> patch(String name, Map<PatchShaderType, String> sources)
    {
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

                        /* TEMP-DIAG text-pack: the lines of the patched fragment that carry the effect (remove when fixed) */
                        int mainAt = patched.fragment().indexOf("void main");
                        int uses = patched.fragment().split("bbsApplyColorMask", -1).length - 1;

                        LoggerFactory.getLogger("BBS/DiagText").info("patched fragment: length={} bbsApplyColorMask occurrences={} mainAt={}", patched.fragment().length(), uses, mainAt);

                        if (mainAt >= 0)
                        {
                            LoggerFactory.getLogger("BBS/DiagText").info("patched main: {}", patched.fragment().substring(mainAt, Math.min(patched.fragment().length(), mainAt + 700)).replace("\r", "").replace("\n", " | "));
                        }

                        for (String line : patched.fragment().split("\n"))
                        {
                            if (line.contains("bbsApplyColorMask(") && !line.contains("vec4 bbsApplyColorMask"))
                            {
                                LoggerFactory.getLogger("BBS/DiagText").info("patched line: {}", line.trim());
                            }
                        }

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

    private IrisColorMaskAdapter()
    {}
}
