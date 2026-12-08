package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.base.BaseValue;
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

    /** Same, but nothing is written when the track already holds that value at the tick. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static boolean insertIfChanged(Replay replay, String property, float tick, Object value)
    {
        KeyframeChannel channel = replay.form.get() == null ? null : replay.properties.getOrCreate(replay.form.get(), property);

        if (channel == null)
        {
            return false;
        }

        if (!channel.isEmpty() && Objects.equals(channel.interpolate(tick), value))
        {
            return true;
        }

        BaseValue.edit(replay.properties, (properties) -> channel.insert(tick, value));

        return true;
    }
}
