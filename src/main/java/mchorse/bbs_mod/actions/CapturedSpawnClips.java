package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.actions.types.item.SpawnEntityActionClip;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.TagParser;

import com.mojang.brigadier.exceptions.CommandSyntaxException;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Keeps the actions of a take from spawning the mobs that the film plays with replays, or each would be seen twice. It goes by the
 * mob and not by its type, so what the capture left out is still spawned.
 */
public final class CapturedSpawnClips
{
    private static final String PASSENGERS = "Passengers";

    private CapturedSpawnClips()
    {}

    /**
     * Switches off the clips that spawn a captured mob, which are kept, and takes the captured riders out of the others. A rider that was not
     * captured, on a mob that was, gets a clip of its own.
     */
    public static void leaveOut(Clips clips, Film film)
    {
        Set<UUID> captured = CapturedMobs.of(film);

        if (captured.isEmpty())
        {
            return;
        }

        List<Clip> alone = new ArrayList<>();

        for (Clip clip : clips.get())
        {
            if (!(clip instanceof SpawnEntityActionClip spawn))
            {
                continue;
            }

            UUID spawned = CapturedMobs.parse(spawn.recordedIdentity.get());

            if (spawned != null && captured.contains(spawned))
            {
                looseRiders(parse(spawn.entityData.get()), captured).forEach((rider) -> alone.add(clipOf(rider, spawn)));
                spawn.enabled.set(false);
            }
            else
            {
                spawn.entityData.set(withoutRiders(spawn.entityData.get(), captured));
            }
        }

        alone.forEach(clips::addClip);
    }

    /** The riders that were not captured, each with the ones it carries, looking through the captured ones. */
    private static List<CompoundTag> looseRiders(CompoundTag mount, Set<UUID> captured)
    {
        List<CompoundTag> loose = new ArrayList<>();
        ListTag riders = mount.getListOrEmpty(PASSENGERS);

        for (int i = 0; i < riders.size(); i++)
        {
            CompoundTag rider = riders.getCompound(i).orElse(null);

            if (rider == null)
            {
                continue;
            }

            UUID id = CapturedMobs.uuidOf(rider);

            if (id == null || captured.contains(id))
            {
                loose.addAll(looseRiders(rider, captured));
            }
            else
            {
                removeRiders(rider, captured);
                loose.add(rider);
            }
        }

        return loose;
    }

    /** The clip that spawns a rider where it was, at the tick of its mount. */
    private static SpawnEntityActionClip clipOf(CompoundTag rider, SpawnEntityActionClip mount)
    {
        SpawnEntityActionClip clip = (SpawnEntityActionClip) mount.copy();
        ListTag position = rider.getListOrEmpty("Pos");

        clip.recordedIdentity.set(CapturedMobs.uuidOf(rider).toString());
        clip.entityData.set(rider.toString());

        if (position.size() == 3)
        {
            clip.posX.set(position.getDoubleOr(0, 0D));
            clip.posY.set(position.getDoubleOr(1, 0D));
            clip.posZ.set(position.getDoubleOr(2, 0D));
        }

        return clip;
    }

    /** @return the NBT of an entity without the riders that were captured; the same text when it has none */
    private static String withoutRiders(String data, Set<UUID> captured)
    {
        if (!data.contains(PASSENGERS))
        {
            return data;
        }

        CompoundTag compound = parse(data);

        return removeRiders(compound, captured) ? compound.toString() : data;
    }

    /** The NBT of a text, empty when it is not one. */
    private static CompoundTag parse(String data)
    {
        try
        {
            return TagParser.parseCompoundFully(data);
        }
        catch (CommandSyntaxException exception)
        {
            return new CompoundTag();
        }
    }

    private static boolean removeRiders(CompoundTag compound, Set<UUID> captured)
    {
        ListTag riders = compound.getListOrEmpty(PASSENGERS);
        boolean removed = riders.removeIf((rider) ->
        {
            UUID id = rider instanceof CompoundTag riderCompound ? CapturedMobs.uuidOf(riderCompound) : null;

            return id != null && captured.contains(id);
        });

        for (int i = 0; i < riders.size(); i++)
        {
            CompoundTag rider = riders.getCompound(i).orElse(null);

            if (rider != null)
            {
                removed |= removeRiders(rider, captured);
            }
        }

        return removed;
    }
}
