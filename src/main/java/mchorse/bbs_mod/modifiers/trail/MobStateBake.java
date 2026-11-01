package mchorse.bbs_mod.modifiers.trail;

/**
 * Animation states of one mob form for the Trail copies: while the form is armed, the state its entity has when it is
 * drawn is recorded once per frame by the time it represents, and the copies read it back at the time they show (the
 * same way {@link mchorse.bbs_mod.cubic.BakedPose} does for model forms). Lives in the form's renderer, in memory only,
 * bounded by the Trail's window; it is emptied as soon as the form has no Trail to feed. Zero-UI.
 */
public final class MobStateBake
{
    /** Longest gap between two recorded frames that still counts as one range (ticks). */
    private static final double MAX_GAP = 4D;
    private static final int MAX_SAMPLES = 4096;

    private final TimedHistory<MobAnimationState> history = new TimedHistory<>(0D, MAX_GAP, MAX_SAMPLES);
    private double armedTime = Double.NaN;

    /** The next draw of the form records its state as the state of {@code time}. */
    public void arm(double time, double window)
    {
        this.history.ensureWindow(window + 2D);
        this.armedTime = time;
    }

    public void disarm()
    {
        this.armedTime = Double.NaN;
    }

    public boolean isArmed()
    {
        return !Double.isNaN(this.armedTime);
    }

    /** Records once per arming. */
    public void record(MobAnimationState state)
    {
        if (this.isArmed())
        {
            this.history.record(this.armedTime, state);
            this.armedTime = Double.NaN;
        }
    }

    /** The state at {@code time}, or {@code null} when the history does not reach it. */
    public MobAnimationState at(double time)
    {
        return this.history.sample(time, MobAnimationState::blend);
    }

    /** The state at {@code time}, or the newest one when {@code time} is the present of a frame that has not recorded yet; {@code null} when neither. */
    public MobAnimationState atPresent(double time)
    {
        return this.history.sampleOrLatest(time, MobAnimationState::blend, MAX_GAP);
    }

    /** Drops everything (the form has no Trail any more). */
    public void clear()
    {
        this.history.clear();
        this.armedTime = Double.NaN;
    }

    public boolean isEmpty()
    {
        return this.history.isEmpty();
    }
}
