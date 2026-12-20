package mchorse.bbs_mod.film.capture;

/**
 * When the film has to play again the rolling sound of a minecart. The game plays it as a loop that never stops while the cart exists, its
 * volume following the speed and the sound following the cart; a clip of the film plays a sound once at one volume, so the loop is made
 * again with clips that start every {@link #OVERLAP}th of the sound and overlap, each at the volume of its moment (and following the cart),
 * for as long as the cart is rolling; a clip also starts at once when the loop gets much louder than the last clip, so a cart that sets off
 * does not roll for the length of the file on the clip it started with. The sounds that overlap add up, so each is made quieter by the
 * square root of how many there are (the rumble is noise, which adds in power). Pure Java.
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
    /** How many clips are sounding at once, at most. */
    public static final int OVERLAP = 4;
    /** The fewest ticks between two clips that start on their time. */
    public static final int MIN_STRIDE = 5;
    /** A louder loop than the last clip started at (by this factor, and this much) starts a clip before its time. */
    private static final float LOUDER = 1.5F;
    private static final float LOUDER_BY = 0.05F;
    /** The fewest ticks between a clip and one that starts early because the loop got louder. */
    private static final int MIN_EARLY = 3;

    private final int stride;
    private final float gain;
    private int nextAt = Integer.MIN_VALUE;
    private int lastAt = Integer.MIN_VALUE;
    private float lastVolume;

    /** @param period the ticks the sound lasts */
    public RollingSoundPlan(int period)
    {
        int length = Math.max(MIN_PERIOD, period);

        this.stride = Math.max(MIN_STRIDE, length / OVERLAP);
        this.gain = (float) (1D / Math.sqrt(Math.max(1D, (double) length / this.stride)));
    }

    /** @return the ticks between two clips that start on their time */
    public int stride()
    {
        return this.stride;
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
     * Notes the cart at a tick, with the volume the game's own loop has then, which is read from the loop and not worked out from the speed.
     *
     * @return the volume to play a clip at from this tick, or a negative number when none is to start now
     */
    public float stepVolume(int tick, float volume)
    {
        if (volume < MIN_VOLUME)
        {
            return -1F;
        }

        boolean early = this.lastAt != Integer.MIN_VALUE && tick - this.lastAt >= MIN_EARLY && volume > this.lastVolume * LOUDER + LOUDER_BY;

        if (tick < this.nextAt && !early)
        {
            return -1F;
        }

        this.nextAt = tick + this.stride;
        this.lastAt = tick;
        this.lastVolume = volume;

        return volume * this.gain;
    }

    /**
     * Notes the cart at a tick.
     *
     * @return the volume to play a clip at from this tick, or a negative number when none is to start now: the cart is silent, or the last
     *         clip started less than a stride ago
     */
    public float step(int tick, double speed)
    {
        return this.stepVolume(tick, volumeAt(speed));
    }
}
