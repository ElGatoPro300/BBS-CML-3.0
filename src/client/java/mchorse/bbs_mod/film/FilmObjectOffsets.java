package mchorse.bbs_mod.film;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.Replays;
import mchorse.bbs_mod.modifiers.array.ArrayModifier;
import mchorse.bbs_mod.modifiers.array.ArrayObjectOffset;
import mchorse.bbs_mod.modifiers.array.ArrayTransform;
import mchorse.bbs_mod.modifiers.trail.CopyEnvironment;

import java.util.function.DoubleFunction;

/**
 * The offset object of the Arrays of a replay: the replay of the film they point to (by uid), read from its
 * movement keys at any time, relative to the replay that carries the Array. A replay that is not there gives no
 * object, so the Array has no step from it.
 */
public final class FilmObjectOffsets
{
    private FilmObjectOffsets()
    {
    }

    /** @return the offset objects for the Arrays of the carrier, or {@code null} when the replay is not in a film */
    public static CopyEnvironment.ObjectOffsets of(Replay carrier)
    {
        if (carrier == null || !(carrier.getParent() instanceof Replays replays))
        {
            return null;
        }

        return (generator) ->
        {
            if (!(generator instanceof ArrayModifier array))
            {
                return null;
            }

            return object(carrier, replays, array.objectReplay.get());
        };
    }

    private static DoubleFunction<ArrayTransform> object(Replay carrier, Replays replays, String uid)
    {
        if (uid.isEmpty())
        {
            return null;
        }

        for (Replay replay : replays.getList())
        {
            if (uid.equals(replay.uid.get()))
            {
                return (time) -> ArrayObjectOffset.relative(place(carrier, (float) time), place(replay, (float) time));
            }
        }

        return null;
    }

    private static ArrayObjectOffset.Place place(Replay replay, float tick)
    {
        return new ArrayObjectOffset.Place(
            replay.keyframes.x.interpolate(tick, 0D),
            replay.keyframes.y.interpolate(tick, 0D),
            replay.keyframes.z.interpolate(tick, 0D),
            replay.keyframes.bodyYaw.interpolate(tick, 0D)
        );
    }
}
