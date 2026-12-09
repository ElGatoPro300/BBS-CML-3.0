package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.api.adapter.replays.ReplayTrackRegistry;
import mchorse.bbs_mod.api.replays.ReplayTrack;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.List;

/**
 * The mounts of a film. A replay that rides has its {@code action_riding} track on (the flag that
 * the player animation already had); a replay that carries another one has a link to it in the
 * track {@code bbs:ridden}, where a keyframe says whom it carries from its tick on.
 */
public final class MountTracks
{
    public static final String RIDDEN = "bbs:ridden";
    /** On the rider: what it rides, from this keyframe on. Many riders can ride the same mount, which the link on the mount cannot say. */
    public static final String MOUNT = "bbs:mount";
    public static final String RIDING = "action_riding";

    private MountTracks()
    {}

    public static void register(ReplayTrackRegistry registry)
    {
        registry.register(new ReplayTrack<>(RIDDEN, KeyframeFactories.MOUNT_LINK, ReplayTrack.Category.ACTIONS, "actions"), null, null);
        registry.register(new ReplayTrack<>(MOUNT, KeyframeFactories.MOUNT_LINK, ReplayTrack.Category.ACTIONS, "actions"), null, null);
    }

    /** Whom the replay carries at the tick. */
    @SuppressWarnings("unchecked")
    public static MountLink riddenAt(Replay replay, float tick)
    {
        return replay.keyframes.get(RIDDEN) instanceof KeyframeChannel<?> channel ? MountResolver.linkAt((KeyframeChannel<MountLink>) channel, tick) : new MountLink();
    }

    /** What the replay rides at the tick, from its own track. */
    @SuppressWarnings("unchecked")
    public static MountLink mountAt(Replay replay, float tick)
    {
        return replay.keyframes.get(MOUNT) instanceof KeyframeChannel<?> channel ? MountResolver.linkAt((KeyframeChannel<MountLink>) channel, tick) : new MountLink();
    }

    /** Whether the replay is a rider at the tick. */
    public static boolean isRiding(Replay replay, float tick)
    {
        return replay.keyframes.get(RIDING) instanceof KeyframeChannel<?> channel && !channel.isEmpty() && ((Double) channel.interpolate(tick)) != 0D;
    }

    /** The riding of the replay at an index: whether it rides and the index of the replay that carries it. */
    public static MountLink resolveRiding(List<Replay> replays, int riderIndex, float tick)
    {
        if (riderIndex < 0 || riderIndex >= replays.size() || replays.get(riderIndex) == null)
        {
            return new MountLink();
        }

        Replay rider = replays.get(riderIndex);
        boolean flag = isRiding(rider, tick);

        if (!flag)
        {
            return new MountLink();
        }

        /* The rider says what it rides; a film where the mounts say whom they carry (2.2) is read too */
        MountLink own = mountAt(rider, tick);
        int mount = own.active && own.replay >= 0 && own.replay < replays.size() ? own.replay : mountOf(replays, riderIndex, tick);

        return MountResolver.riding(true, mount);
    }

    public static int mountOf(List<Replay> replays, int riderIndex, float tick)
    {
        return MountResolver.mountOf(replays.size(), (i) -> replays.get(i) == null ? null : riddenAt(replays.get(i), tick), riderIndex);
    }

    /** Drops the links to a rider from a tick on, when that rider is recorded again; the links to other riders stay. */
    @SuppressWarnings("unchecked")
    public static void removeLinksFrom(Replay replay, float tick, int riderIndex)
    {
        if (riderIndex >= 0 && replay.keyframes.get(RIDDEN) instanceof KeyframeChannel<?> channel)
        {
            ((KeyframeChannel<MountLink>) channel).removeFrom(tick, (link) -> link.active && link.replay == riderIndex);
        }
    }
}
