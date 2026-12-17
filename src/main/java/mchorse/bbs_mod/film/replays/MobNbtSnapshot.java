package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.data.NbtPathOverlay;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import net.minecraft.nbt.CompoundTag;

import java.util.function.Predicate;

/**
 * The whole NBT of the mob form of a replay at a tick: its base NBT with what every track says there put over it, as the
 * playback builds it. It is the single listing of the NBT that the tracks split into keys. The entries of the data tracker
 * are not part of an NBT.
 */
public final class MobNbtSnapshot
{
    private MobNbtSnapshot()
    {}

    /** The NBT at the tick, or {@code null} when the replay has no mob form. */
    public static CompoundTag of(Replay replay, float tick)
    {
        return of(replay, tick, (id) -> false);
    }

    /** @param skip the ids of the channels that are not applied */
    public static CompoundTag of(Replay replay, float tick, Predicate<String> skip)
    {
        if (replay == null || !(replay.form.get() instanceof MobForm form))
        {
            return null;
        }

        /* The tracks are applied to a form made for this, so the one of the film is not touched */
        MobForm probe = new MobForm();

        probe.mobNBT.set(form.mobNBT.getOriginalValue());

        for (KeyframeChannel<?> channel : replay.properties.properties.values())
        {
            if (!skip.test(channel.getId()))
            {
                replay.properties.applyPreviewProperty(probe, channel, tick);
            }
        }


        return NbtPathOverlay.of(probe.mobNBT.get(), probe.trackValues.nbt(), probe.trackValues.absent());
    }
}
