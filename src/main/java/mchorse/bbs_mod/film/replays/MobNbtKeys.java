package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.film.capture.nbt.NbtTrackId;
import mchorse.bbs_mod.film.capture.nbt.NbtTrackValue;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * Writes keyframes of the NBT tracks of a replay by hand (a key added, an NBT pasted). The caller wraps the writes in
 * one change of the replay's properties.
 */
public final class MobNbtKeys
{
    private MobNbtKeys()
    {}

    /**
     * Writes the value of a key at the tick.
     *
     * @param before what the key had until then, or {@code null} to write no keyframe before; it goes on the tick before
     *               only when the track is new, so what was shown before the tick stays as it was
     * @return true when the track is new
     */
    public static boolean write(FormProperties properties, String key, NbtTrackValue value, float tick, NbtTrackValue before)
    {
        return write(properties, key, value, tick, before, false);
    }

    /** @param steps whether every keyframe holds until the next one, also the ones of numbers */
    @SuppressWarnings("unchecked")
    public static boolean write(FormProperties properties, String key, NbtTrackValue value, float tick, NbtTrackValue before, boolean steps)
    {
        KeyframeChannel<NbtTrackValue> channel = properties.registerChannel(NbtTrackId.of(key), KeyframeFactories.NBT_VALUE);
        boolean created = channel.isEmpty();

        if (created && before != null && tick >= 1F)
        {
            insert(channel, tick - 1F, before, steps);
        }

        insert(channel, tick, value, steps);

        return created;
    }

    /** A value holds until the next keyframe, except the numbers that move smoothly, which are lines. */
    private static void insert(KeyframeChannel<NbtTrackValue> channel, float tick, NbtTrackValue value, boolean steps)
    {
        int index = channel.insert(tick, value);

        if (steps || !(value.enabled() && value.isReal()))
        {
            channel.getKeyframes().get(index).getInterpolation().setInterp(Interpolations.CONST);
        }
    }
}
