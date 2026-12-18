package mchorse.bbs_mod.film.capture;

/**
 * When the film has to play again the rolling sound of a minecart. The game plays it as a loop that never stops while the cart exists, its
 * volume following the speed; a clip of the film plays a sound once, so the loop is made again every time the sound ends, for as long as
 * the cart is rolling. Pure Java.
 */
public final class RollingSoundPlan
{
    /** The speed in blocks a tick under which the cart is silent (the game's own limit). */
    public static final float MIN_SPEED = 0.01F;
    /** The speed at which the volume stops rising. */
    public static final float MAX_SPEED = 0.5F;
    /** The volume at that speed. */
    public static final float TOP_VOLUME = 0.7F;
    /** The shortest sound that is made again; a shorter one would make a clip every tick. */
    public static final int MIN_PERIOD = 4;

    private final int period;
    private int nextAt = Integer.MIN_VALUE;

    /** @param period the ticks the sound lasts */
    public RollingSoundPlan(int period)
    {
        this.period = Math.max(MIN_PERIOD, period);
    }

    /** @return the volume of the game's loop at a speed, which is nothing under {@link #MIN_SPEED} */
    public static float volumeAt(double speed)
    {
        if (speed < MIN_SPEED)
        {
            return 0F;
        }

        return (float) (Math.min(speed, MAX_SPEED) * TOP_VOLUME);
    }

    /**
     * Notes the cart at a tick.
     *
     * @return the volume to play the sound at from this tick, or a negative number when it is not to start now: the cart is silent, or the
     *         last time it started is still sounding
     */
    public float step(int tick, double speed)
    {
        float volume = volumeAt(speed);

        if (volume <= 0F || tick < this.nextAt)
        {
            return -1F;
        }

        this.nextAt = tick + this.period;

        return volume;
    }
}
