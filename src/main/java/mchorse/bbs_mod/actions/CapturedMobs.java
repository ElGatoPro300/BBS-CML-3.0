package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.MobForm;

import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.TagParser;

import com.mojang.brigadier.exceptions.CommandSyntaxException;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Which mobs of the world a film plays with replays: the form of a captured mob keeps the UUID it had. */
public final class CapturedMobs
{
    private static final String UUID_KEY = "UUID";

    private CapturedMobs()
    {}

    public static Set<UUID> of(Film film)
    {
        Set<UUID> mobs = new HashSet<>();

        for (Replay replay : film.replays.getList())
        {
            UUID id = uuidOf(replay);

            if (id != null)
            {
                mobs.add(id);
            }
        }

        return mobs;
    }

    public static boolean contains(Film film, UUID mob)
    {
        for (Replay replay : film.replays.getList())
        {
            if (mob.equals(uuidOf(replay)))
            {
                return true;
            }
        }

        return false;
    }

    /** The UUID that a text has, or {@code null} when it is not one. */
    public static UUID parse(String uuid)
    {
        try
        {
            return UUID.fromString(uuid);
        }
        catch (IllegalArgumentException exception)
        {
            return null;
        }
    }

    /** The UUID of an entity in its NBT, or {@code null}. */
    static UUID uuidOf(CompoundTag compound)
    {
        return compound.get(UUID_KEY) instanceof IntArrayTag array && array.getAsIntArray().length == 4
            ? UUIDUtil.uuidFromIntArray(array.getAsIntArray())
            : null;
    }

    /** The UUID in the NBT of a mob form, or {@code null}. */
    public static UUID uuidOf(String nbt)
    {
        if (!nbt.contains(UUID_KEY))
        {
            return null;
        }

        try
        {
            return uuidOf(TagParser.parseCompoundFully(nbt));
        }
        catch (CommandSyntaxException exception)
        {
            return null;
        }
    }

    private static UUID uuidOf(Replay replay)
    {
        return replay.form.get() instanceof MobForm mob ? uuidOf(mob.mobNBT.get()) : null;
    }
}
