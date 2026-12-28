package mchorse.bbs_mod.modifiers.motion;

/**
 * How what follows a motion comes in little by little. Zero-UI.
 *
 * @param ticks  how long it takes since the motion starts; 0 is at once
 * @param active how long the modifier has been on, in ticks, as it does not start before that
 */
public record MotionEntry(float ticks, float active)
{
    public static final MotionEntry NONE = new MotionEntry(0F, Float.MAX_VALUE);

    /** Ticks: how far before the window it looks at most for where the motion started. */
    private static final float FURTHEST = 10F;

    public boolean isNone()
    {
        return !(this.ticks > 0F);
    }

    /**
     * How far back the motion has to be known, in ticks.
     *
     * @param window how far back what follows it looks
     * @param times  how many times that way it is long
     */
    public float reach(float window, float times)
    {
        return this.isNone() ? window : window + Math.max(this.ticks, Math.min(FURTHEST, window * (times - 1F)));
    }

    /** @return how much of it is there after some ticks of motion, 0 to 1 */
    public float share(float moving)
    {
        return this.isNone() ? 1F : MotionTolerance.smooth(Math.min(moving, this.active) / this.ticks);
    }
}
