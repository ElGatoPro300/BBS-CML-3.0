package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.actions.types.item.SpawnEntityActionClip;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.StringNbtReader;

import com.mojang.brigadier.exceptions.CommandSyntaxException;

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

    /** Switches off the clips that spawn a captured mob, which are kept, and takes the captured riders out of the others. */
    public static void leaveOut(Clips clips, Film film)
    {
        Set<UUID> captured = CapturedMobs.of(film);

        if (captured.isEmpty())
        {
            return;
        }

        for (Clip clip : clips.get())
        {
            if (!(clip instanceof SpawnEntityActionClip spawn))
            {
                continue;
            }

            UUID spawned = CapturedMobs.parse(spawn.recordedIdentity.get());

            if (spawned != null && captured.contains(spawned))
            {
                spawn.enabled.set(false);
            }
            else
            {
                spawn.entityData.set(withoutRiders(spawn.entityData.get(), captured));
            }
        }
    }

    /** @return the NBT of an entity without the riders that were captured; the same text when it has none */
    public static String withoutRiders(String data, Set<UUID> captured)
    {
        if (!data.contains(PASSENGERS))
        {
            return data;
        }

        try
        {
            NbtCompound compound = StringNbtReader.parse(data);

            return removeRiders(compound, captured) ? compound.toString() : data;
        }
        catch (CommandSyntaxException exception)
        {
            return data;
        }
    }

    private static boolean removeRiders(NbtCompound compound, Set<UUID> captured)
    {
        NbtList riders = compound.getList(PASSENGERS, NbtElement.COMPOUND_TYPE);
        boolean removed = riders.removeIf((rider) ->
        {
            UUID id = CapturedMobs.uuidOf((NbtCompound) rider);

            return id != null && captured.contains(id);
        });

        for (int i = 0; i < riders.size(); i++)
        {
            removed |= removeRiders(riders.getCompound(i), captured);
        }

        return removed;
    }
}
