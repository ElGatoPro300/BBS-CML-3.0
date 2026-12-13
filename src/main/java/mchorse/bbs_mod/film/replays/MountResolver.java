package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.function.IntFunction;

/**
 * Who rides whom, as plain numbers. A rider has its "riding" flag on, and the mount says whom it
 * carries with a link in its own "ridden" channel; the link is read at the tick, and before the
 * first keyframe a link is off (a channel of one keyframe would otherwise apply it at every tick).
 */
public final class MountResolver
{
    private MountResolver()
    {}

    /** The link of a channel at a tick: off before its first keyframe. */
    public static MountLink linkAt(KeyframeChannel<MountLink> channel, float tick)
    {
        if (channel == null || channel.isEmpty())
        {
            return new MountLink();
        }

        Keyframe<MountLink> first = channel.get(0);

        if (first == null || tick < first.getTick())
        {
            return new MountLink();
        }

        if (channel.getKeyframes().size() == 1)
        {
            return first.getValue().copy();
        }

        return channel.interpolate(tick).copy();
    }

    /**
     * The index of the replay that carries the rider, or -1 when none says so.
     *
     * @param count how many replays the film has
     * @param riddenOf the link of the replay at an index, at the tick that is asked
     */
    public static int mountOf(int count, IntFunction<MountLink> riddenOf, int riderIndex)
    {
        for (int i = 0; i < count; i++)
        {
            MountLink ridden = riddenOf.apply(i);

            if (ridden != null && ridden.active && ridden.replay == riderIndex)
            {
                return i;
            }
        }

        return -1;
    }

    /** The riding of a rider: off when the flag is off, else on with the replay of its mount, or none when it sits alone. */
    public static MountLink riding(boolean riderFlag, int mountIndex)
    {
        if (!riderFlag)
        {
            return new MountLink();
        }

        return new MountLink(true, mountIndex >= 0 ? mountIndex : MountLink.NO_REPLAY);
    }
}
