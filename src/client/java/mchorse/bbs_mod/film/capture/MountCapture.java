package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.film.replays.MountLink;
import mchorse.bbs_mod.film.replays.MountResolver;
import mchorse.bbs_mod.film.replays.MountTracks;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * Writes the mounts of a take into the replays: the rider gets its riding flag, and the replay of
 * the mount gets a link to the rider in its ridden track. Only a change is written.
 */
final class MountCapture
{
    private MountCapture()
    {}

    /** The riding flag of a rider at the tick (1 when it rides, 0 when it does not). */
    @SuppressWarnings("unchecked")
    static void writeRiding(Replay rider, boolean riding, int tick)
    {
        if (!(rider.keyframes.get(MountTracks.RIDING) instanceof KeyframeChannel<?> raw))
        {
            return;
        }

        KeyframeChannel<Double> channel = (KeyframeChannel<Double>) raw;
        double current = channel.isEmpty() ? 0D : channel.interpolate(tick);
        double value = riding ? 1D : 0D;

        if (current != value)
        {
            BaseValue.edit(rider.keyframes, (keyframes) -> channel.insert(tick, value));
        }
    }

    /** The link of the mount to its rider at the tick, when it is not already what the track says. */
    @SuppressWarnings("unchecked")
    static void writeRidden(Replay mount, int riderIndex, int tick)
    {
        if (!(mount.keyframes.get(MountTracks.RIDDEN) instanceof KeyframeChannel<?> raw))
        {
            return;
        }

        KeyframeChannel<MountLink> channel = (KeyframeChannel<MountLink>) raw;
        MountLink link = new MountLink(true, riderIndex);

        if (!MountResolver.linkAt(channel, tick).hasSameTarget(link))
        {
            BaseValue.edit(mount.keyframes, (keyframes) -> channel.insert(tick, link));
        }
    }
}
