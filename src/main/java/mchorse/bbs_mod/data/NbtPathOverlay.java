package mchorse.bbs_mod.data;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.capture.nbt.FlatNbt;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.StringNbtReader;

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
    public static NbtCompound of(String base, Map<String, BaseType> values, Set<String> absent)
    {
        NbtCompound compound = new NbtCompound();

        try
        {
            compound = (new StringNbtReader(new StringReader(base))).parseCompound();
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
    public static void remove(NbtCompound root, String path)
    {
        String[] segments = path.split(FlatNbt.SEPARATOR);
        NbtCompound current = root;

        for (int i = 0; i < segments.length - 1; i++)
        {
            if (!(current.get(segments[i]) instanceof NbtCompound next))
            {
                return;
            }

            current = next;
        }

        current.remove(segments[segments.length - 1]);
    }

    /** Whether the NBT has a value at the path. */
    public static boolean has(NbtCompound root, String path)
    {
        String[] segments = path.split(FlatNbt.SEPARATOR);
        NbtCompound current = root;

        for (int i = 0; i < segments.length - 1; i++)
        {
            if (!(current.get(segments[i]) instanceof NbtCompound next))
            {
                return false;
            }

            current = next;
        }

        return current.contains(segments[segments.length - 1]);
    }

    private static void put(NbtCompound root, String path, NbtElement value)
    {
        if (value == null)
        {
            return;
        }

        String[] segments = path.split(FlatNbt.SEPARATOR);
        NbtCompound current = root;

        for (int i = 0; i < segments.length - 1; i++)
        {
            NbtElement next = current.get(segments[i]);

            /* A value that is not a compound is replaced by one when a longer path goes through it */
            if (!(next instanceof NbtCompound))
            {
                next = new NbtCompound();
                current.put(segments[i], next);
            }

            current = (NbtCompound) next;
        }

        current.put(segments[segments.length - 1], value);
    }
}
