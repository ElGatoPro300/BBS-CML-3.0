package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.Replays;

import org.joml.Vector3f;

/**
 * Where the replay a wave starts from stands, seen from the replay that is crossed. Both are read from the movement keys of
 * the film at one tick, so scrubbing, playing and exporting agree; anchors and what modifiers do to the movement are not seen.
 */
public final class ReplayOrigin
{
    private ReplayOrigin()
    {
    }

    /**
     * @param owner the replay whose forms the wave crosses
     * @param from  the uid of the replay the change comes from (see Replay#uid); empty for none
     * @param to    the uid of the replay it goes to
     * @param mix   how far the change has gone, from 0 to 1
     * @return the position in blocks in the frame of {@code owner} (its place, turned by its body yaw), or {@code null} when the
     * film has neither replay; a missing one leaves the other alone
     */
    public static Vector3f offset(Replay owner, String from, String to, float mix, float tick)
    {
        return between(place(owner, tick), place(find(owner, from), tick), place(find(owner, to), tick), mix);
    }

    /**
     * The same from the places themselves, each a position and a body yaw in degrees; {@code start} or {@code end} may be
     * {@code null} for a replay that is not there.
     */
    public static Vector3f between(double[] self, double[] start, double[] end, float mix)
    {
        if (self == null || (start == null && end == null))
        {
            return null;
        }

        if (start == null || end == null)
        {
            start = end = start == null ? end : start;
        }

        double x = start[0] + (end[0] - start[0]) * mix - self[0];
        double y = start[1] + (end[1] - start[1]) * mix - self[1];
        double z = start[2] + (end[2] - start[2]) * mix - self[2];

        return new Vector3f((float) x, (float) y, (float) z).rotateY((float) Math.toRadians(self[3]));
    }

    /** @return the replay of the film of {@code owner} with that uid, or {@code null} */
    private static Replay find(Replay owner, String uid)
    {
        if (uid == null || uid.isEmpty() || !(owner.getParent() instanceof Replays replays))
        {
            return null;
        }

        for (Replay replay : replays.getList())
        {
            if (uid.equals(replay.uid.get()))
            {
                return replay;
            }
        }

        return null;
    }

    /** @return the position and the body yaw (degrees) of a replay at a tick of the film */
    private static double[] place(Replay replay, float tick)
    {
        if (replay == null)
        {
            return null;
        }

        float local = replay.looping.get() > 0 ? tick % replay.looping.get() : tick;

        return new double[] {
            replay.keyframes.x.interpolate(local),
            replay.keyframes.y.interpolate(local),
            replay.keyframes.z.interpolate(local),
            replay.keyframes.bodyYaw.interpolate(local)
        };
    }
}
