package mchorse.bbs_mod.film.world;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** World positions the replays of a film pass through; the world around them is kept even out of every camera. */
public final class ReplayAnchors
{
    public static final int MAX_POINTS = 4000;

    private ReplayAnchors()
    {}

    /** A position of a replay (feet) at a tick. */
    public record Anchor(double x, double y, double z)
    {}

    public static List<Anchor> collect(Film film, int interval, int duration)
    {
        List<Anchor> anchors = new ArrayList<>();
        int step = Math.max(1, interval) * 2;

        for (Replay replay : film.replays.getList())
        {
            /* A relative replay is played from wherever the player stands: it has no fixed place in the world */
            if (!replay.enabled.get() || replay.keyframes.x.isEmpty() || replay.isCameraRelative())
            {
                continue;
            }

            TreeSet<Integer> ticks = new TreeSet<>();

            for (int tick = 0; tick <= duration; tick += step)
            {
                ticks.add(tick);
            }

            for (int tick : ticks)
            {
                double x = replay.keyframes.x.interpolate(tick, 0D);
                double y = replay.keyframes.y.interpolate(tick, 0D);
                double z = replay.keyframes.z.interpolate(tick, 0D);

                if (Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z))
                {
                    anchors.add(new Anchor(x, y, z));
                }

                if (anchors.size() >= MAX_POINTS)
                {
                    return anchors;
                }
            }
        }

        return anchors;
    }
}
