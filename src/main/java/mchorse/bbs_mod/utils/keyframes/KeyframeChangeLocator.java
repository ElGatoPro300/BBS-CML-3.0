package mchorse.bbs_mod.utils.keyframes;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.DataPath;

import java.util.Map;
import java.util.Objects;

/**
 * Finds the first keyframe that differs between two serialized versions of a value (an undo or a redo of an edit): the channel it is in and its tick.
 * Zero-UI, pure data.
 */
public final class KeyframeChangeLocator
{
    /** The channel (by its path) and the tick of the first keyframe that changed */
    public record Change(DataPath channel, float tick)
    {}

    private KeyframeChangeLocator()
    {}

    /**
     * @param path   where the values live
     * @param result the version the undo left (the keyframe is read from it, or from {@code other} when it is gone)
     * @return the first change found, or {@code null} when no keyframe differs
     */
    public static Change find(DataPath path, BaseType result, BaseType other)
    {
        if (path == null || result == null || other == null)
        {
            return null;
        }

        return walk(path, result, other);
    }

    private static Change walk(DataPath path, BaseType result, BaseType other)
    {
        if (Objects.equals(result, other))
        {
            return null;
        }

        if (result instanceof MapType map && other instanceof MapType otherMap)
        {
            if (map.get("keyframes") instanceof ListType list && otherMap.get("keyframes") instanceof ListType otherList)
            {
                return channelChange(path, list, otherList);
            }

            for (Map.Entry<String, BaseType> entry : map)
            {
                BaseType counterpart = otherMap.get(entry.getKey());

                if (counterpart != null)
                {
                    Change change = walk(path.getChild(entry.getKey()), entry.getValue(), counterpart);

                    if (change != null)
                    {
                        return change;
                    }
                }
            }
        }
        else if (result instanceof ListType list && other instanceof ListType otherList)
        {
            for (int i = 0, c = Math.min(list.size(), otherList.size()); i < c; i++)
            {
                Change change = walk(path.getChild(String.valueOf(i)), list.get(i), otherList.get(i));

                if (change != null)
                {
                    return change;
                }
            }
        }

        return null;
    }

    private static Change channelChange(DataPath path, ListType list, ListType other)
    {
        int count = Math.max(list.size(), other.size());

        for (int i = 0; i < count; i++)
        {
            BaseType a = i < list.size() ? list.get(i) : null;
            BaseType b = i < other.size() ? other.get(i) : null;

            if (!Objects.equals(a, b))
            {
                BaseType source = a != null ? a : b;

                return source instanceof MapType map ? new Change(path, map.getFloat("tick")) : null;
            }
        }

        return null;
    }
}
