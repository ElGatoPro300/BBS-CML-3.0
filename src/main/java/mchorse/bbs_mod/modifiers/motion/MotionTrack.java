package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.modifiers.trail.IStateBlend;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.DoubleUnaryOperator;

/**
 * How something reaches back in time: the moments it has to be looked at, and how old each of them counts as. What moves all the time is looked at
 * along the window. What a Step Interpolation holds is looked at once in each hold, from the one that is shown back to the first one before the window:
 * however short the window is, it reaches the hold before, and the way between two holds is a straight one. Zero-UI.
 */
public final class MotionTrack
{
    /** The most holds a path goes back through. */
    private static final int MAX_STEPS = 8;
    /** How many times in a tick what moves is looked at: something that starts at once is seen in its first frame, and a fast turn is not taken for a bounce. */
    private static final int PER_TICK = 4;
    private static final int MAX_MOMENTS = 16;
    /** The longest way the whole ticks are looked at in: a slow spring goes on with what was left of a movement for as long. */
    private static final int MAX_TICKS = 40;
    /** Ticks: how far before the start of a hold the one before it is looked for. */
    private static final double BEFORE = 0.02D;

    private final boolean held;
    private final double[] times;
    private final double[] ages;
    private final int last;

    /**
     * @param shown  the time that is shown at a time when a Step holds it, or {@code null} when it moves all the time
     * @param now    the moment that is drawn
     * @param window how far back to look, in ticks
     * @param first  the moment the past starts at
     */
    public static MotionTrack of(DoubleUnaryOperator shown, double now, double window, double first)
    {
        if (shown == null)
        {
            double reach = Math.max(0D, Math.min(window, now - first));

            return new MotionTrack(false, new double[] {now, now - reach}, new double[] {0D, reach}, reach > 0D ? 1 : 0);
        }

        double[] times = new double[MAX_STEPS + 1];
        double[] ages = new double[MAX_STEPS + 1];
        double present = shown.applyAsDouble(now);
        double start = present;
        int last = 0;

        times[0] = now;

        while (last < MAX_STEPS && ages[last] < window && start - BEFORE >= first)
        {
            double before = shown.applyAsDouble(start - BEFORE);

            /* Nothing is held there: the Step was not on yet */
            if (!(before < start))
            {
                break;
            }

            last += 1;
            /* The middle of the hold, as far as it can be from the frames that show the ones around it */
            times[last] = (Math.max(before, first) + start) * 0.5D;
            ages[last] = present - before;
            start = before;
        }

        return new MotionTrack(true, times, ages, last);
    }

    /**
     * The whole ticks between two moments. What a film moves goes straight on from one to the next, so it is on them that it stops or turns at once: what is known only around them would have it go on
     * for a while. None when they are so far apart that it is not looked at in such detail.
     */
    public static List<Double> ticks(double from, double to)
    {
        List<Double> ticks = new ArrayList<>();

        for (double tick = Math.floor(from) + 1D; to - from <= MAX_TICKS && tick < to; tick++)
        {
            ticks.add(tick);
        }

        return ticks;
    }

    /** How many steps a path of some ticks is looked at in. */
    public static int steps(double span)
    {
        return span <= 0D ? 0 : Math.max(2, Math.min(MAX_MOMENTS, (int) Math.ceil(span * PER_TICK)));
    }

    private MotionTrack(boolean held, double[] times, double[] ages, int last)
    {
        this.held = held;
        this.times = times;
        this.ages = ages;
        this.last = last;
    }

    /** How many ticks it reaches back. */
    public double span()
    {
        return this.ages[this.last];
    }

    /** Adds the moments that have to be known. */
    public void collect(Collection<Double> out)
    {
        if (this.held)
        {
            for (int i = 0; i <= this.last; i++)
            {
                out.add(this.times[i]);
            }

            return;
        }

        int steps = steps(this.span());

        for (int i = 0; i <= steps; i++)
        {
            out.add(steps == 0 ? this.times[0] : this.times[0] - this.span() * i / steps);
        }
    }

    /**
     * @param fraction from 0 (what is drawn now) to 1 (the start of the window)
     * @return what it was like there, or {@code null} when it is not known
     */
    <S> S at(double fraction, MotionPast<S> past, IStateBlend<S> blend)
    {
        double age = this.span() * fraction;

        if (!this.held)
        {
            return past.at(this.times[0] - age, false);
        }

        int i = 0;

        while (i < this.last && this.ages[i + 1] <= age)
        {
            i += 1;
        }

        S to = past.at(this.times[i], true);

        if (to == null || i == this.last || age <= this.ages[i])
        {
            return to;
        }

        S from = past.at(this.times[i + 1], true);

        return from == null ? null : blend.blend(to, from, (age - this.ages[i]) / (this.ages[i + 1] - this.ages[i]));
    }
}
