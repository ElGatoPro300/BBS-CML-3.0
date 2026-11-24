package mchorse.bbs_mod.modifiers.step;

/**
 * The time of the Step Interpolation modifier: ticks snapped to a grid. Pure data, no Minecraft. A tick {@code t} reads as
 * {@code floor((t - offset) / step) * step + offset}, so every value that is read at the stepped time holds until the next
 * step. The grid is global (it does not depend on the keys of a channel), so every target that uses it steps together.
 */
public final class StepClock
{
    public static final float DEFAULT_STEP = 2F;
    public static final float MIN_STEP = 0.1F;
    public static final float MAX_STEP = 1000F;
    public static final float MAX_OFFSET = 1000F;

    private StepClock()
    {}

    /** @return the tick the values are read at; a tick that is not a number is returned as it is */
    public static float stepped(float tick, float step, float offset)
    {
        if (!Float.isFinite(tick))
        {
            return tick;
        }

        double size = size(step);
        double shift = Float.isFinite(offset) ? offset : 0D;

        return (float) (Math.floor((tick - shift) / size) * size + shift);
    }

    /** @return the number of the step the tick falls in (the index a held value is refreshed on) */
    public static long index(float tick, float step, float offset)
    {
        if (!Float.isFinite(tick))
        {
            return 0L;
        }

        double shift = Float.isFinite(offset) ? offset : 0D;

        return (long) Math.floor((tick - shift) / size(step));
    }

    private static double size(float step)
    {
        return Float.isFinite(step) ? Math.max(MIN_STEP, Math.min(MAX_STEP, step)) : DEFAULT_STEP;
    }
}
