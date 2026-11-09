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
