package mchorse.bbs_mod.models.blockbench;

import mchorse.bbs_mod.cubic.CubicModelAnimator;
import mchorse.bbs_mod.math.molang.expressions.MolangExpression;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.List;

/** One axis of an animation, as keyframes that can have two values and as bezier curves between them. Times are in ticks. */
final class BlockbenchCurve
{
    /** Keyframes this near are one keyframe with two values. */
    static final double SAME_TIME = 0.01D;
    private static final double SAME_VALUE = 0.00001D;
    private static final int FEWEST_SAMPLES = 12;
    private static final int MOST_SAMPLES = 64;
    private static final int SEARCH_STEPS = 48;

    final List<Key> keys = new ArrayList<>();
    /** The interpolation from each key to the next one. */
    final List<IInterp> interps = new ArrayList<>();
    final List<Piece> pieces = new ArrayList<>();
    /** Whether every value is a number, so the curve is known. */
    final boolean constant;
    /** Whether Blockbench gives the same curve out of the interpolations. */
    boolean exact = true;
    int sampled;

    private final KeyframeChannel<MolangExpression> channel;
    private final double rest;

    /** @param split whether it has two values, which can be the same: a smooth curve ends there either way */
    record Key(double time, MolangExpression pre, MolangExpression post, boolean split) {}

    /** A bezier curve on the plane of time and value. */
    record Piece(double[] times, double[] values)
    {
        double start()
        {
            return this.times[0];
        }

        double end()
        {
            return this.times[3];
        }

        boolean isLinear()
        {
            double third = (this.times[3] - this.times[0]) / 3D;
            double slope = (this.values[3] - this.values[0]) / 3D;

            return Math.abs(this.times[1] - this.times[0] - third) < SAME_TIME && Math.abs(this.times[3] - this.times[2] - third) < SAME_TIME
                && Math.abs(this.values[1] - this.values[0] - slope) < SAME_VALUE && Math.abs(this.values[3] - this.values[2] - slope) < SAME_VALUE;
        }

        /** The two parts of the curve at each side of a time. */
        Piece[] split(double time)
        {
            double low = 0D;
            double high = 1D;

            for (int i = 0; i < SEARCH_STEPS; i++)
            {
                double middle = (low + high) / 2D;

                if (cut(this.times, middle)[1][0] < time) low = middle;
                else high = middle;
            }

            double[][] t = cut(this.times, high);
            double[][] v = cut(this.values, high);

            t[0][3] = t[1][0] = time;

            return new Piece[] {new Piece(t[0], v[0]), new Piece(t[1], v[1])};
        }

        private static double[][] cut(double[] p, double x)
        {
            double a = p[0] + (p[1] - p[0]) * x;
            double b = p[1] + (p[2] - p[1]) * x;
            double c = p[2] + (p[3] - p[2]) * x;
            double d = a + (b - a) * x;
            double e = b + (c - b) * x;
            double f = d + (e - d) * x;

            return new double[][] {{p[0], a, d, f}, {f, e, c, p[3]}};
        }
    }

    BlockbenchCurve(KeyframeChannel<MolangExpression> channel, double rest)
    {
        boolean constant = true;

        this.channel = channel;
        this.rest = rest;

        for (Keyframe<MolangExpression> frame : channel.getKeyframes())
        {
            constant &= MolangExpression.isExpressionConstant(frame.getValue());
        }

        this.constant = constant;

        List<Keyframe<MolangExpression>> frames = channel.getKeyframes();
        int previous = -1;

        for (int i = 0; i < frames.size(); i++)
        {
            int last = i;

            while (last + 1 < frames.size() && frames.get(last + 1).getTick() - frames.get(last).getTick() < SAME_TIME)
            {
                last += 1;
            }

            if (previous >= 0)
            {
                this.addSegment(frames, previous, i);
            }

            this.keys.add(new Key(frames.get(last).getTick(), frames.get(i).getValue(), frames.get(last).getValue(), last > i));
            previous = last;
            i = last;
        }
    }

    private void addSegment(List<Keyframe<MolangExpression>> frames, int from, int to)
    {
        Keyframe<MolangExpression> a = frames.get(from);
        Keyframe<MolangExpression> b = frames.get(to);
        IInterp interp = b.getInterpolation().getInterp();

        this.interps.add(interp);

        boolean curved = interp == Interpolations.HERMITE;
        boolean known = curved || interp == Interpolations.LINEAR || interp == Interpolations.CONST || interp == Interpolations.BEZIER;

        this.exact &= known && a.getDuration() <= 0F;

        if (!this.constant)
        {
            return;
        }

        double start = a.getValue().get();
        double end = b.getValue().get();
        double gap = b.getTick() - a.getTick();

        if (!known || a.getDuration() > 0F)
        {
            this.addSamples(a.getTick(), b.getTick(), start, end);

            return;
        }

        double[] times = {a.getTick(), a.getTick() + gap / 3D, b.getTick() - gap / 3D, b.getTick()};
        double[] values = {start, start + (end - start) / 3D, end - (end - start) / 3D, end};

        if (curved)
        {
            Keyframe<MolangExpression> before = frames.get(Math.max(0, from - 1));
            Keyframe<MolangExpression> after = frames.get(Math.min(frames.size() - 1, to + 1));

            values[1] = start + (end - before.getValue().get()) / 6D;
            values[2] = end - (after.getValue().get() - start) / 6D;

            /* The curve of Blockbench does not look past a keyframe with two values */
            this.exact &= from == 0 || a.getTick() - before.getTick() >= SAME_TIME || isSame(before, a);
            this.exact &= to == frames.size() - 1 || after.getTick() - b.getTick() >= SAME_TIME || isSame(after, b);
        }
        else if (interp == Interpolations.CONST)
        {
            values[1] = values[2] = values[3] = start;
        }
        else if (interp == Interpolations.BEZIER)
        {
            times[1] = a.getTick() + MathUtils.clamp(a.rx, 0D, gap);
            times[2] = b.getTick() - MathUtils.clamp(b.lx, 0D, gap);
            values[1] = start + a.ry;
            values[2] = end + b.ly;
        }

        this.pieces.add(new Piece(times, values));
    }

    private static boolean isSame(Keyframe<MolangExpression> a, Keyframe<MolangExpression> b)
    {
        return Math.abs(a.getValue().get() - b.getValue().get()) < SAME_VALUE;
    }

    /** An interpolation Blockbench does not have is made of short lines, one for each tick or shorter. */
    private void addSamples(double from, double to, double start, double end)
    {
        int count = (int) MathUtils.clamp(Math.ceil(to - from), FEWEST_SAMPLES, MOST_SAMPLES);
        double before = start;

        for (int i = 1; i <= count; i++)
        {
            double a = from + (to - from) * (i - 1) / count;
            double b = from + (to - from) * i / count;
            double value = i == count ? end : CubicModelAnimator.sampleChannel(this.channel, (float) b, this.rest);

            this.pieces.add(line(a, b, before, value));
            before = value;
        }

        this.sampled += 1;
    }

    static Piece line(double from, double to, double start, double end)
    {
        double gap = (to - from) / 3D;
        double slope = (end - start) / 3D;

        return new Piece(new double[] {from, from + gap, to - gap, to}, new double[] {start, start + slope, end - slope, end});
    }

    /** The part of the curve between two times that have no keyframe in the middle. */
    Piece getPiece(double from, double to)
    {
        if (this.keys.isEmpty())
        {
            return line(from, to, this.rest, this.rest);
        }

        Key last = this.keys.get(this.keys.size() - 1);

        if (from >= last.time() - SAME_TIME)
        {
            return line(from, to, last.post().get(), last.post().get());
        }

        for (Piece piece : this.pieces)
        {
            if (piece.end() - SAME_TIME <= from)
            {
                continue;
            }

            if (piece.start() >= to - SAME_TIME)
            {
                break;
            }

            Piece part = piece;

            if (from > part.start() + SAME_TIME) part = part.split(from)[1];
            if (to < part.end() - SAME_TIME) part = part.split(to)[0];

            return part;
        }

        double first = this.keys.get(0).pre().get();

        return line(from, to, first, first);
    }

    double getFirst()
    {
        return this.keys.isEmpty() ? this.rest : this.keys.get(0).pre().get();
    }

    double getLast()
    {
        return this.keys.isEmpty() ? this.rest : this.keys.get(this.keys.size() - 1).post().get();
    }

    /** The key at a time, or null when the axis has none there. */
    Key getKey(double time)
    {
        for (Key key : this.keys)
        {
            if (Math.abs(key.time() - time) < SAME_TIME)
            {
                return key;
            }
        }

        return null;
    }
}
