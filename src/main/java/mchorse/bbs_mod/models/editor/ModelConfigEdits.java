package mchorse.bbs_mod.models.editor;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/** Applies only edited value paths, preserving unsupported fields and authored representations. */
final class ModelConfigEdits
{
    static MapType apply(MapType original, MapType before, MapType after)
    {
        MapType result = original.copy().asMap();
        Set<String> keys = new HashSet<>(before.keys());
        keys.addAll(after.keys());
        for (String key : keys)
        {
            BaseType oldValue = before.get(key);
            BaseType newValue = after.get(key);
            if (Objects.equals(oldValue, newValue))
            {
                continue;
            }
            if (newValue == null)
            {
                result.remove(key);
            }
            else if (oldValue != null && oldValue.isMap() && newValue.isMap())
            {
                result.put(key, apply(original.getMap(key), oldValue.asMap(), newValue.asMap()));
            }
            else
            {
                result.put(key, newValue.copy());
            }
        }
        return result;
    }
}
