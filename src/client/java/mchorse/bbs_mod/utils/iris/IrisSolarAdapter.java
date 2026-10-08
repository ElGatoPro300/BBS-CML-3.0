package mchorse.bbs_mod.utils.iris;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;

import org.slf4j.LoggerFactory;

import java.util.EnumMap;
import java.util.Map;

/** Optional pack integration; never mutates Iris cached sources. */
public final class IrisSolarAdapter
{
    public static Map<PatchShaderType, String> patch(String name, Map<PatchShaderType, String> sources)
    {
        String pack = Iris.getCurrentPackName();
        if (sources == null || !(pack.startsWith("BSL_v10.") || pack.startsWith("ComplementaryReimagined_r5.8.1"))) return sources;
        try
        {
            Map<PatchShaderType, String> result = new EnumMap<>(PatchShaderType.class);
            for (Map.Entry<PatchShaderType, String> entry : sources.entrySet())
            {
                result.put(entry.getKey(), entry.getValue() == null ? null : SolarShaderTransformer.transform(entry.getValue()));
            }
            return result;
        }
        catch (RuntimeException e)
        {
            LoggerFactory.getLogger("BBS/Solar").warn("Celestial integration unavailable for {}: {}", name, e.getMessage());
            return sources;
        }
    }

    private IrisSolarAdapter()
    {}
}
