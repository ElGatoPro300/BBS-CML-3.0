package mchorse.bbs_mod.film.capture;

/**
 * When the film has to play again the rolling sound of a minecart. The game plays it as a loop that never stops while the cart exists, its
 * volume following the speed and the sound following the cart; a clip of the film plays a sound once at one volume, so the loop is made
 * again with clips one after another in a single row, each starting when the one before ends (and following the cart). A clip has one
 * volume for its whole length, so it takes the average of the loop's volume over the time it covers, which the plan gives back when the
 * clip is closed. Pure Java.
 */
public final class RollingSoundPlan
{
    /** The speed in blocks a tick under which the cart is silent (the game's own limit). */
    public static final float MIN_SPEED = 0.01F;
    /** The speed at which the volume stops rising. */
    public static final float MAX_SPEED = 0.5F;
    /** The volume at that speed. */
    public static final float TOP_VOLUME = 0.7F;
    /** The volume of the game's loop under which it is not heard. */
    public static final float MIN_VOLUME = 0.005F;
    /** The shortest sound that is made again; a shorter one would make a clip every tick. */
    public static final int MIN_PERIOD = 4;

    private final int period;
    private int nextAt = Integer.MIN_VALUE;
    private float sum;
    private int count;
    private float closed = -1F;

    /** @param period the ticks the sound lasts */
    public RollingSoundPlan(int period)
    {
        this.period = Math.max(MIN_PERIOD, period);
    }

    /** @return the ticks between the start of a clip and the start of the next */
    public int period()
    {
        return this.period;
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

    /** @return the average volume heard since the clip that is sounding started, or a negative number when none is */
    public float average()
    {
        return this.count > 0 ? this.sum / this.count : -1F;
    }

    /** @return the average volume of the clip that the last start closed, or a negative number when none was closed; it is given once */
    public float takeClosed()
    {
        float result = this.closed;

        this.closed = -1F;

        return result;
    }

    /**
     * Notes the cart at a tick, with the volume the game's own loop has then, which is read from the loop and not worked out from the speed.
     *
     * @return the volume to start a clip at, or a negative number when none is to start now: the loop is not heard, or the clip that
     *         sounds has not ended
     */
    public float stepVolume(int tick, float volume)
    {
        if (volume < MIN_VOLUME)
        {
            return -1F;
        }

        if (tick < this.nextAt)
        {
            this.sum += volume;
            this.count += 1;

            return -1F;
        }

        this.closed = this.average();
        this.sum = volume;
        this.count = 1;
        this.nextAt = tick + this.period;

        return volume;
    }

    /** Notes the cart at a tick from its speed; see {@link #stepVolume(int, float)}. */
    public float step(int tick, double speed)
    {
        return this.stepVolume(tick, volumeAt(speed));
    }
}
