package mchorse.bbs_mod.effects.color.render.iris;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;

import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;

/** Version-specific boundary; failed recognition leaves the original program untouched. */
public final class IrisColorMaskAdapter
{
    public static Map<PatchShaderType, String> patch(String name, Map<PatchShaderType, String> sources)
    {
        String pack = Iris.getCurrentPackName();
        boolean bsl = pack.startsWith("BSL_v10.");
        boolean complementary = pack.startsWith("ComplementaryReimagined_r5.8.1")
            || pack.startsWith("ComplementaryReimagined_r5.9");
        if (sources == null || name == null || !name.startsWith("entities_")
            || !(bsl || complementary)
            || sources.get(PatchShaderType.VERTEX) == null || sources.get(PatchShaderType.FRAGMENT) == null
            || sources.get(PatchShaderType.GEOMETRY) != null || sources.get(PatchShaderType.TESS_CONTROL) != null
            || sources.get(PatchShaderType.TESS_EVAL) != null)
        {
            return sources;
        }

        try
        {
            ColorMaskShaderTransformer.Sources patched = ColorMaskShaderTransformer.transform(
                sources.get(PatchShaderType.VERTEX), sources.get(PatchShaderType.FRAGMENT), bsl);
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
