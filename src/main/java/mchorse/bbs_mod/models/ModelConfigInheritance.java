package mchorse.bbs_mod.models;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.Map;

/**
 * How a model config that sits over another one of the same model (the one of a folder over the one that ships with the mod) is read. By default the config that wins is the whole config: the
 * ones below it are not read. A config that says {@code "inherit_base": true} keeps the keys it does not write from the config below it, and that one decides the same for the one under it. A key
 * the config writes replaces the key of the base whole (a list or a map is not mixed), so {@code "disabledBones": []} clears the list of the base. Zero-UI, pure data.
 */
public final class ModelConfigInheritance
{
    public static final String KEY = "inherit_base";

    private ModelConfigInheritance()
    {}

    /** @return whether the config keeps the keys it does not write from the config below it */
    public static boolean inherits(MapType config)
    {
        return config != null && config.getBool(KEY);
    }

    /**
     * @return a new config: the keys of the base, with every key of the layer put over them (the flag of the layer is kept, so a later read of the result still knows how it was made)
     */
    public static MapType merge(MapType base, MapType layer)
    {
        MapType result = base.copy().asMap();

        for (Map.Entry<String, BaseType> entry : layer)
        {
            result.put(entry.getKey(), entry.getValue().copy());
        }

        return result;
    }
}
