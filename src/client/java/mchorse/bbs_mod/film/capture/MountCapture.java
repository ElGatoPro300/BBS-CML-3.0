package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.film.replays.MountLink;
import mchorse.bbs_mod.film.replays.MountResolver;
import mchorse.bbs_mod.film.replays.MountTracks;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * Writes the mounts of a take into the replays: the rider gets its riding flag and a link to the
 * replay of what it rides, in its own track. Only a change is written.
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

    /**
     * What the rider rides at the tick (the replay of the mount, or none when the mount is not in the film),
     * on the track of the rider, when it is not already what that track says.
     */
    @SuppressWarnings("unchecked")
    static void writeMount(Replay rider, int mountIndex, int tick)
    {
        if (!(rider.keyframes.get(MountTracks.MOUNT) instanceof KeyframeChannel<?> raw))
        {
            return;
        }

        KeyframeChannel<MountLink> channel = (KeyframeChannel<MountLink>) raw;
        MountLink link = mountIndex >= 0 ? new MountLink(true, mountIndex) : new MountLink();

        if (!MountResolver.linkAt(channel, tick).hasSameTarget(link))
        {
            BaseValue.edit(rider.keyframes, (keyframes) -> channel.insert(tick, link));
        }
    }
}
