package mchorse.bbs_mod.film.converter.domain.mineimator;

import org.joml.Quaterniond;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

/**
 * Makes keyframes out of what a track is at every frame. The keyframes of the project stay, with their easing, wherever they
 * already say it; where they do not (a turn on several axes, a parent that moves, a path) the segment gets keyframes in
 * between, as few as the tolerance allows.
 */
final class MineimatorFitter
{
    /**
     * What the numbers of a track are.
     *
     * @param tolerance how far each number may be
     * @param rotation where the three angles of a turn start, or -1. They are judged together, as the turn they make
     * @param hold from which number on they jump at each keyframe instead of going to the next one
     */
    record Shape(double[] tolerance, int rotation, int hold)
    {}

    /** @param value the numbers of the track at that frame */
    record Key(int frame, double[] value, MineimatorEasing easing)
    {}

    private static final MineimatorEasing JUMP = MineimatorEasing.of("instant", null);

    /** What the track is at each frame. */
    private final List<double[]> values;
    private final Shape shape;
    private final Set<Integer> jumps;
    private final List<Key> keys = new ArrayList<>();

    /** @param jumps the frames where something changes at once */
    static List<Key> fit(List<double[]> values, List<MineimatorKeyframe> source, Set<Integer> jumps, Shape shape)
    {
        return new MineimatorFitter(values, jumps, shape).fit(source);
    }

    private MineimatorFitter(List<double[]> values, Set<Integer> jumps, Shape shape)
    {
        this.values = values;
        this.jumps = jumps;
        this.shape = shape;
    }

    private List<Key> fit(List<MineimatorKeyframe> source)
    {
        int last = this.values.size() - 1;
        TreeMap<Integer, MineimatorEasing> anchors = new TreeMap<>();

        if (this.isStill(0, last))
        {
            return List.of(new Key(0, this.values.get(0), MineimatorEasing.LINEAR));
        }

        for (MineimatorKeyframe keyframe : source)
        {
            /* A keyframe between two frames has no sample: what it does is found by the frames around it */
            if (keyframe.frame() == Math.rint(keyframe.frame()) && keyframe.frame() >= 0D && keyframe.frame() <= last)
            {
                anchors.put((int) keyframe.frame(), keyframe.easing());
            }
        }

        /* The ends are only needed when the track moves out of its own keyframes */
        if (anchors.isEmpty() || !this.isStill(0, anchors.firstKey()))
        {
            anchors.putIfAbsent(0, MineimatorEasing.LINEAR);
        }

        if (!this.isStill(anchors.lastKey(), last))
        {
            anchors.putIfAbsent(last, MineimatorEasing.LINEAR);
        }

        List<Integer> frames = new ArrayList<>(anchors.keySet());

        for (int i = 0; i < frames.size() - 1; i++)
        {
            this.segment(frames.get(i), frames.get(i + 1), anchors.get(frames.get(i)));
        }

        int end = frames.get(frames.size() - 1);

        this.keys.add(new Key(end, this.values.get(end), MineimatorEasing.LINEAR));

        return this.keys;
    }

    private void segment(int from, int to, MineimatorEasing easing)
    {
        if (this.getWorst(from, to, easing) < 0)
        {
            this.keys.add(new Key(from, this.values.get(from), easing));

            return;
        }

        int worst = this.getWorst(from, to, MineimatorEasing.LINEAR);

        if (worst >= 0)
        {
            this.segment(from, worst, MineimatorEasing.LINEAR);
            this.segment(worst, to, MineimatorEasing.LINEAR);

            return;
        }

        boolean jump = to == from + 1 && this.jumps.contains(to) && !this.isStill(from, to);

        this.keys.add(new Key(from, this.values.get(from), jump ? JUMP : MineimatorEasing.LINEAR));
    }

    private boolean isStill(int from, int to)
    {
        double[] first = this.values.get(from);

        for (int i = from + 1; i <= to; i++)
        {
            double[] value = this.values.get(i);

            for (int j = 0; value != first && j < value.length; j++)
            {
                if (Math.abs(value[j] - first[j]) > this.shape.tolerance[j] * 0.01D)
                {
                    return false;
                }
            }
        }

        return true;
    }

    /** The frame of a segment that is the farthest from its easing, or -1 when all of them are within the tolerance. */
    private int getWorst(int from, int to, MineimatorEasing easing)
    {
        double[] a = this.values.get(from);
        double[] b = this.values.get(to);
        double most = 1D;
        int worst = -1;

        /* A segment between two frames in a row has nothing to compare, but an easing that jumps needs what comes after */
        for (int i = from + 1; i < to; i++)
        {
            double error = this.getError(a, b, easing.at((i - from) / (double) (to - from)), this.values.get(i));

            if (error > most)
            {
                most = error;
                worst = i;
            }
        }

        return worst;
    }

    /** How many times the tolerance a value is away from the way between two others. */
    private double getError(double[] a, double[] b, double progress, double[] value)
    {
        double error = 0D;
        double turn = 0D;

        for (int i = 0; i < value.length; i++)
        {
            double way = i >= this.shape.hold ? 0D : progress;
            double away = Math.abs(a[i] + (b[i] - a[i]) * way - value[i]) / this.shape.tolerance[i];

            if (this.shape.rotation >= 0 && i >= this.shape.rotation && i < this.shape.rotation + 3)
            {
                turn = Math.max(turn, away);
            }
            else
            {
                error = Math.max(error, away);
            }
        }

        if (turn > 0.3D)
        {
            int x = this.shape.rotation;
            Quaterniond way = MineimatorRotation.toQuaternion(a[x] + (b[x] - a[x]) * progress, a[x + 1] + (b[x + 1] - a[x + 1]) * progress, a[x + 2] + (b[x + 2] - a[x + 2]) * progress);

            turn = MineimatorRotation.getDifference(way, MineimatorRotation.toQuaternion(value[x], value[x + 1], value[x + 2])) / this.shape.tolerance[x];
        }

        return Math.max(error, turn);
    }
}
