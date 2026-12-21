package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.Objects;

/** Writes keyframes of the form properties of a replay (fire, visibility, death time) during a capture. */
final class ReplayPropertyWriter
{
    private ReplayPropertyWriter()
    {}

    /** Puts a keyframe at the tick; false when the replay has no such animatable property. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static boolean insert(Replay replay, String property, float tick, Object value)
    {
        KeyframeChannel channel = replay.form.get() == null ? null : replay.properties.getOrCreate(replay.form.get(), property);

        if (channel == null)
        {
            return false;
        }

        BaseValue.edit(replay.properties, (properties) -> channel.insert(tick, value));

        return true;
    }

    /** Puts a keyframe at the tick that goes on to the next with the smooth interpolation of the film. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static boolean insertSmooth(Replay replay, String property, float tick, Object value)
    {
        KeyframeChannel channel = replay.form.get() == null ? null : replay.properties.getOrCreate(replay.form.get(), property);

        if (channel == null)
        {
            return false;
        }

        BaseValue.edit(replay.properties, (properties) ->
        {
            int index = channel.insert(tick, value);

            channel.get(index).getInterpolation().setInterp(Interpolations.HERMITE);
        });

        return true;
    }

    /**
     * Makes the track hold the value before its first keyframe. A track that starts at the tick of an event (the death of a mob) would
     * otherwise hold that first value from the start of the film, so the mob would be dead and red the whole time before.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static void insertBaseline(Replay replay, String property, float tick, Object value)
    {
        KeyframeChannel channel = replay.form.get() == null ? null : replay.properties.getOrCreate(replay.form.get(), property);

        if (channel != null && channel.findAtOrBefore(tick - 1F) == null && channel.findAtOrBefore(tick) == null)
        {
            BaseValue.edit(replay.properties, (properties) -> channel.insert(Math.max(tick - 1F, 0F), value));
        }
    }

    /** Same, but nothing is written when the track already holds that value at the tick. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static boolean insertIfChanged(Replay replay, String property, float tick, Object value)
    {
        KeyframeChannel channel = replay.form.get() == null ? null : replay.properties.getOrCreate(replay.form.get(), property);

        if (channel == null)
        {
            return false;
        }

        /* A number that goes on at the same step moves the end of its line instead of adding a keyframe */
        if (channel.canExtendLine(tick, value))
        {
            BaseValue.edit(replay.properties, (properties) -> channel.extendLine(tick, value));

            return true;
        }

        if (!channel.isEmpty() && Objects.equals(channel.interpolate(tick), value))
        {
            return true;
        }

        BaseValue.edit(replay.properties, (properties) -> channel.insert(tick, value));

        return true;
    }
}
