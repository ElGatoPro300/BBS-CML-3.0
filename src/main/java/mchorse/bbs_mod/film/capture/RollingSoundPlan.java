package mchorse.bbs_mod.film.capture;

import java.util.ArrayList;
import java.util.List;

/**
 * The volume the game's rolling loop of a minecart has at each tick of one stretch of rolling, from the tick it is heard to the tick it goes
 * quiet. The game plays that sound as one loop, so the film makes it as one looping clip whose volume follows these samples (section 40).
 * Pure Java.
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
    /** The shortest sound length that is taken from a file. */
    public static final int MIN_PERIOD = 4;

    private final List<Float> samples = new ArrayList<>();
    private int start;

    /** @return the volume of the game's loop at a speed, which is nothing under {@link #MIN_SPEED} */
    public static float volumeAt(double speed)
    {
        if (speed < MIN_SPEED)
        {
            return 0F;
        }

        return (float) (Math.min(speed, MAX_SPEED) * TOP_VOLUME);
    }

    /** The loop is heard from this tick: a stretch of rolling starts, with this volume as its first sample. */
    public void begin(int tick, float volume)
    {
        this.samples.clear();
        this.start = tick;
        this.samples.add(volume);
    }

    /** The loop has this volume at a tick of the stretch. */
    public void sample(int tick, float volume)
    {
        int index = tick - this.start;

        while (this.samples.size() <= index)
        {
            this.samples.add(0F);
        }

        this.samples.set(index, volume);
    }

    /** @return the volume at each tick of the stretch, the first being its start, and the plan is left empty */
    public float[] end()
    {
        float[] result = new float[this.samples.size()];

        for (int i = 0; i < result.length; i++)
        {
            result[i] = this.samples.get(i);
        }

        this.samples.clear();

        return result;
    }
}
