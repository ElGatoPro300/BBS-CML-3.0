package mchorse.bbs_mod.data;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.capture.nbt.FlatNbt;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;

import com.mojang.brigadier.StringReader;

import java.util.Map;
import java.util.Set;

/**
 * An NBT with values put over it, each in the place its flat path says. The NBT is parsed as it is and only the paths
 * are written, so everything else in it (an array such as the UUID, what no value says) goes through as it was.
 */
public final class NbtPathOverlay
{
    private NbtPathOverlay()
    {}

    /**
     * @param base   the NBT in text form; an empty compound when it does not parse
     * @param values the values by flat path; may be {@code null}
     * @param absent the flat paths that are taken out of the NBT before the values are written; may be {@code null}
     */
    public static CompoundTag of(String base, Map<String, BaseType> values, Set<String> absent)
    {
        CompoundTag compound = new CompoundTag();

        try
        {
            compound = (new TagParser(new StringReader(base))).readStruct();
        }
        catch (Exception exception)
        {}

        if (absent != null)
        {
            for (String path : absent)
            {
                remove(compound, path);
            }
        }

        if (values != null)
        {
            for (Map.Entry<String, BaseType> entry : values.entrySet())
            {
                put(compound, entry.getKey(), DataStorageUtils.toNbt(entry.getValue()));
            }
        }

        return compound;
    }

    /** Takes the value at the path out of the NBT, when it is there. */
    public static void remove(CompoundTag root, String path)
    {
        String[] segments = path.split(FlatNbt.SEPARATOR);
        CompoundTag current = root;

        for (int i = 0; i < segments.length - 1; i++)
        {
            if (!(current.get(segments[i]) instanceof CompoundTag next))
            {
                return;
            }

            current = next;
        }

        current.remove(segments[segments.length - 1]);
    }

    /** Whether the NBT has a value at the path. */
    public static boolean has(CompoundTag root, String path)
    {
        String[] segments = path.split(FlatNbt.SEPARATOR);
        CompoundTag current = root;

        for (int i = 0; i < segments.length - 1; i++)
        {
            if (!(current.get(segments[i]) instanceof CompoundTag next))
            {
                return false;
            }

            current = next;
        }

        return current.contains(segments[segments.length - 1]);
    }

    /** The keys of {@code wanted} that {@code written} does not have, inside compounds too; copies. */
    public static CompoundTag missing(CompoundTag wanted, CompoundTag written)
    {
        CompoundTag missing = new CompoundTag();

        for (String key : wanted.getAllKeys())
        {
            Tag value = wanted.get(key);
            Tag present = written.get(key);

            if (present == null)
            {
                missing.put(key, value.copy());
            }
            else if (value instanceof CompoundTag inside && present instanceof CompoundTag other)
            {
                CompoundTag deeper = missing(inside, other);

                if (!deeper.isEmpty())
                {
                    missing.put(key, deeper);
                }
            }
        }

        return missing;
    }

    /** Adds to {@code target} the keys of {@code extra} that it does not have, inside compounds too; nothing is replaced. */
    public static void addMissing(CompoundTag target, CompoundTag extra)
    {
        for (String key : extra.getAllKeys())
        {
            Tag value = extra.get(key);
            Tag present = target.get(key);

            if (present == null)
            {
                target.put(key, value.copy());
            }
            else if (value instanceof CompoundTag inside && present instanceof CompoundTag other)
            {
                addMissing(other, inside);
            }
        }
    }

    private static void put(CompoundTag root, String path, Tag value)
    {
        if (value == null)
        {
            return;
        }

        String[] segments = path.split(FlatNbt.SEPARATOR);
        CompoundTag current = root;

        for (int i = 0; i < segments.length - 1; i++)
        {
            Tag next = current.get(segments[i]);

            /* A value that is not a compound is replaced by one when a longer path goes through it */
            if (!(next instanceof CompoundTag))
            {
                next = new CompoundTag();
                current.put(segments[i], next);
            }

            current = (CompoundTag) next;
        }

        current.put(segments[segments.length - 1], value);
    }
}
