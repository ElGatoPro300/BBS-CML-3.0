package mchorse.bbs_mod.film.replays.pov;

import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;

/** Discrete recorded state never anticipates a future key, including fractional exact keys. */
public final class PovTrackSampling
{
    public static <T> Keyframe<T> preceding(KeyframeChannel<T> channel, float tick)
    {
        KeyframeSegment<T> segment = channel.findSegment(tick);
        if (segment == null)
        {
            return null;
        }
        Keyframe<T> key = segment.b.getTick() <= tick ? segment.b : segment.a;
        return key.getTick() > tick ? null : key;
    }

    public static <T> T held(KeyframeChannel<T> channel, float tick, T fallback)
    {
        Keyframe<T> key = preceding(channel, tick);
        return key == null ? fallback : key.getValue();
    }

    public static float timer(KeyframeChannel<Integer> channel, float tick, boolean descending)
    {
        Keyframe<Integer> key = preceding(channel, tick);
        if (key == null || key.getValue() <= 0)
        {
            return 0F;
        }
        return Math.max(0F, key.getValue() + (descending ? -1F : 1F) * (tick - key.getTick()));
    }

    private PovTrackSampling()
    {}
}
