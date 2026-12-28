package mchorse.bbs_mod.film.converter.domain.tracks;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.replays.InterpolationMigration;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.interps.easings.Easings;

import java.util.Set;

/**
 * How far along a segment is at a tick in BBS FS, where a keyframe can move the middle of its segment in time ({@code motion_shift})
 * and can advance in steps of some ticks ({@code step_tick}).
 *
 * @param tick     where the segment starts
 * @param gap      ticks to the next keyframe
 * @param duration ticks the change takes, which can be less
 * @param shift    how much later its middle comes, from -0.49 to 0.49
 * @param late     how many ticks after the first pass of its loop it is
 * @param interp   its interpolation, as it is saved
 */
public record FsMotion(float tick, float gap, float duration, double shift, float late, BaseType interp)
{
    public static final String STEP_TICK = "step_tick";

    private static final double MAX_SHIFT = 0.49D;
    /** The curves that go through several keyframes, where two moved segments agree on the speed they meet at. */
    private static final Set<String> SPLINES = Set.of(
        Interpolations.CUBIC.getKey(), Interpolations.HERMITE.getKey(), Interpolations.BSPLINE.getKey(),
        Interpolations.AUTO.getKey(), Interpolations.AUTO_CLAMPED.getKey()
    );

    public static FsMotion read(MapType key, float tick, float next)
    {
        BaseType interp = key.get("interp");
        float duration = key.getFloat("duration");
        double shift = key.getDouble("motion_shift");

        if (!Double.isFinite(shift) || InterpolationMigration.id(interp).equals(Interpolations.CONST.getKey()))
        {
            shift = 0D;
        }

        return new FsMotion(tick, next - tick, duration > 0F ? duration : next - tick, MathUtils.clamp(shift, -MAX_SHIFT, MAX_SHIFT), key.getFloat(FsLoopKey.LATE), interp);
    }

    /** One half of the way with a speed at each end; the whole of it covers {@code width} of the time. */
    private static double half(double t, double width, double start, double end)
    {
        double secant = 0.5D / width;
        double product = t * (1D - t);

        return 0.5D * (secant * t * t + start * product) / (secant + (start + end - 2D * secant) * product);
    }

    public boolean isSpline()
    {
        return SPLINES.contains(InterpolationMigration.id(this.interp));
    }

    public boolean isStepped()
    {
        return InterpolationMigration.id(this.interp).equals(STEP_TICK);
    }

    /**
     * @param previous the segment before, or null
     * @param next     the segment after, or null
     * @return the progress to give to the interpolation, or straight to the values when it is stepped
     */
    public double progress(float tick, FsMotion previous, FsMotion next)
    {
        /* A float, as there: a step can start one tick later because of how it is rounded */
        float x = this.duration == 0F ? 0F : MathUtils.clamp((tick - this.tick) / this.duration, 0F, 1F);

        x = x <= 0F || x >= 1F ? x : (float) this.shifted(x, previous, next);

        return this.isStepped() ? this.stepped(x) : x;
    }

    private double shifted(double x, FsMotion previous, FsMotion next)
    {
        double middle = 0.5D + this.shift;
        double startSlope = (1D - middle) / middle;
        double endSlope = middle / (1D - middle);
        double start = startSlope;
        double end = endSlope;

        if (this.isSpline() && this.isWhole())
        {
            if (previous != null && previous.isSpline() && previous.isWhole())
            {
                start = Math.sqrt(startSlope * (0.5D + previous.shift) / (0.5D - previous.shift));
            }

            if (next != null && next.isSpline() && next.isWhole())
            {
                end = Math.sqrt(endSlope * (0.5D - next.shift) / (0.5D + next.shift));
            }
        }

        if (start == startSlope && end == endSlope)
        {
            return x * (1D - middle) / (middle + (1D - 2D * middle) * x);
        }

        double speed = 1D / (4D * middle * (1D - middle));

        return x <= middle
            ? half(x / middle, middle, start, speed)
            : 0.5D + half((x - middle) / (1D - middle), 1D - middle, speed, end);
    }

    /** Whether the change takes all the time there is, so it can go on into the next one. */
    private boolean isWhole()
    {
        return this.gap > 0F && this.duration == this.gap;
    }

    /** The steps are counted from the tick 0 of the film, not from the keyframe, as they were in the first pass of a loop. */
    private double stepped(double progress)
    {
        ListType args = InterpolationMigration.arguments(this.interp);
        double step = Math.max(1D, Math.floor(argument(args, 0)));
        double easing = MathUtils.clamp(argument(args, 1), -1D, 1D);
        double rounding = argument(args, 2);
        double phase = argument(args, 3);
        double start = this.tick - this.late;
        double x = progress;

        if (easing > 0D)
        {
            x = Lerps.lerp(x, Easings.EXP.calculate(null, x), easing);
        }
        else if (easing < 0D)
        {
            x = Lerps.lerp(x, 1D - Easings.EXP.calculate(null, 1D - x), -easing);
        }

        double count = (start + x * this.duration - phase) / step;

        count = rounding > 0D ? Math.ceil(count) : rounding < 0D ? Math.round(count) : Math.floor(count);

        return this.duration == 0F ? 0D : MathUtils.clamp((count * step + phase - start) / this.duration, 0D, 1D);
    }

    private static double argument(ListType args, int index)
    {
        return index < args.size() ? args.getDouble(index) : 0D;
    }
}
