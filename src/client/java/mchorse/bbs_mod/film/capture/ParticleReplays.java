package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.Replays;

/** Makes the replays that hold only particles (a Particle group or a Particle stream), for the capture and the conversions. */
final class ParticleReplays
{
    private ParticleReplays()
    {}

    /**
     * Adds a replay for particles, with no form yet. It has no shadow: there is no body to cast it.
     *
     * @param position where the replay stands
     */
    static Replay add(Replays replays, String label, double[] position)
    {
        Replay replay = replays.addReplay();

        replay.shadow.set(false);
        replay.label.set(label);
        replay.keyframes.x.insert(0F, position[0]);
        replay.keyframes.y.insert(0F, position[1]);
        replay.keyframes.z.insert(0F, position[2]);

        return replay;
    }
}
