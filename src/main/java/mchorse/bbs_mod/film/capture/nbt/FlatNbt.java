package mchorse.bbs_mod.film.capture.nbt;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Turns an NBT compound into flat keys, one per value, and back. A key is the path of the value, its
 * segments joined with {@link #SEPARATOR}. A compound is flattened only when it is small: it has at most
 * {@link #LEAF_LIMIT} numbers or strings in it, no list or array, no empty compound and no key that has the
 * separator in it. Anything else (a list, an array, a big compound such as the brain of a villager) stays
 * whole as one value, so a track of it holds that value as one string and never turns into dozens of tracks.
 */
public final class FlatNbt
{
    public static final String SEPARATOR = "/";
    public static final int LEAF_LIMIT = 8;

    private FlatNbt()
    {}

    /**
     * The flat values of a compound, in the order of the sorted keys; the values are copies. A key of the
     * top level that has the separator in it is left out, as no path could say where it goes (no entity writes one).
     */
    public static Map<String, BaseType> flatten(MapType compound)
    {
        Map<String, BaseType> flat = new LinkedHashMap<>();

        if (compound != null)
        {
            for (Map.Entry<String, BaseType> entry : new TreeMap<>(compound.elements).entrySet())
            {
                if (!entry.getKey().contains(SEPARATOR))
                {
                    flattenInto(entry.getKey(), entry.getValue(), flat);
                }
            }
        }

        return flat;
    }

    /** A new compound with the flat values put back where their paths say. */
    public static MapType unflatten(Map<String, BaseType> flat)
    {
        return overlay(null, flat);
    }

    /** A copy of {@code base} with the flat values put over it; {@code base} may be {@code null}. */
    public static MapType overlay(MapType base, Map<String, BaseType> values)
    {
        MapType result = base == null ? new MapType() : (MapType) base.copy();

        if (values != null)
        {
            for (Map.Entry<String, BaseType> entry : values.entrySet())
            {
                put(result, entry.getKey(), entry.getValue());
            }
        }

        return result;
    }

    /** Whether the compound is turned into one flat key per value, and not kept whole. */
    public static boolean isFlattenable(MapType compound)
    {
        if (compound.isEmpty())
        {
            return false;
        }

        int leaves = countLeaves(compound);

        return leaves >= 0 && leaves <= LEAF_LIMIT;
    }

    private static void flattenInto(String path, BaseType value, Map<String, BaseType> flat)
    {
        if (value instanceof MapType map && isFlattenable(map))
        {
            for (Map.Entry<String, BaseType> entry : new TreeMap<>(map.elements).entrySet())
            {
                flattenInto(path + SEPARATOR + entry.getKey(), entry.getValue(), flat);
            }

            return;
        }

        flat.put(path, value.copy());
    }

    /** How many numbers and strings the compound has inside, or -1 when it has something that cannot be flattened. */
    private static int countLeaves(MapType compound)
    {
        int count = 0;

        for (Map.Entry<String, BaseType> entry : compound.elements.entrySet())
        {
            BaseType value = entry.getValue();

            if (entry.getKey().contains(SEPARATOR))
            {
                return -1;
            }

            if (value instanceof MapType map)
            {
                int inside = map.isEmpty() ? -1 : countLeaves(map);

                if (inside < 0)
                {
                    return -1;
                }

                count += inside;
            }
            else if (BaseType.isPrimitive(value))
            {
                count += 1;
            }
            else
            {
                return -1;
            }
        }

        return count;
    }

    private static void put(MapType root, String path, BaseType value)
    {
        String[] segments = path.split(SEPARATOR);
        MapType current = root;

        for (int i = 0; i < segments.length - 1; i++)
        {
            BaseType next = current.get(segments[i]);

            /* A value that is not a compound is replaced by one when a longer path goes through it */
            if (!(next instanceof MapType))
            {
                next = new MapType();
                current.put(segments[i], next);
            }

            current = (MapType) next;
        }

        current.put(segments[segments.length - 1], value.copy());
    }
}
