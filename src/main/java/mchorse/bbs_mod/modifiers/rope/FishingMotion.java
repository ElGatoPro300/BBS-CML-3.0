package mchorse.bbs_mod.modifiers.rope;

import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;
import java.util.Random;

/**
 * What the fish of a line does over time, with the numbers of the game: where its wake is, how
 * often it splashes and how the bobber goes down. All of it is worked out from the tick, so a
 * film looks the same whenever it is read.
 */
public final class FishingMotion
{
    /** The turn of a wake in a tick, in degrees: the game adds two random halves of it, one against the other. */
    public static final float WIGGLE = 9.188F;
    /** Blocks the wake is away for each tick the fish has left. */
    private static final float BLOCKS_PER_TICK = 0.1F;
    /** As far as the wake of the game starts, and the closest one without an end gets. */
    private static final float FAR = 8F;
    private static final float CLOSE = 2F;
    /** The wake stops turning past this: no approach of the game is as long. */
    private static final int MAX_TURNS = 200;
    /** The ticks the bobber takes to go down on the bite. */
    private static final float SINK = 2F;

    private FishingMotion()
    {}

    /**
     * The phase at the tick, read from the keys of the state: they hold from one to the next, so the state began at the
     * first key of the run that says it and ends at the first one that says another.
     *
     * @param keys the track of the state, or {@code null} for a state that is not keyed
     */
    public static FishPhase phase(KeyframeChannel<Float> keys, FishState state, float tick)
    {
        List<Keyframe<Float>> list = keys == null ? List.of() : keys.getKeyframes();
        int at = -1;

        for (int i = 0; i < list.size() && list.get(i).getTick() <= tick; i++)
        {
            at = i;
        }

        int first = at;

        while (first > 0 && FishState.at(list.get(first - 1).getValue()) == state)
        {
            first -= 1;
        }

        float start = first < 0 ? 0F : list.get(first).getTick();
        float left = -1F;

        for (int i = at + 1; i < list.size(); i++)
        {
            if (FishState.at(list.get(i).getValue()) != state)
            {
                left = list.get(i).getTick() - tick;

                break;
            }
        }

        return new FishPhase(state, start, Math.max(0F, tick - start), left);
    }

    /**
     * @param distance the blocks asked for, 0 to follow the game: nearer the fewer ticks it has left, and when nothing
     *                 says when it arrives, coming in from afar and staying close
     */
    public static float distance(float distance, FishPhase phase)
    {
        if (distance > 0F)
        {
            return distance;
        }

        if (phase.left() >= 0F)
        {
            return Math.min(FAR, phase.left() * BLOCKS_PER_TICK);
        }

        return Math.max(CLOSE, FAR - phase.elapsed() * BLOCKS_PER_TICK);
    }

    /**
     * The direction the wake comes from, in degrees: where it starts, turned a little every tick since.
     *
     * @param seed the same all along one approach
     */
    public static float angle(long seed, boolean randomDirection, float direction, float wiggle, float elapsed)
    {
        Random random = new Random(seed * 0x9E3779B97F4A7C15L);
        float start = random.nextFloat() * 360F;
        float angle = randomDirection ? start : direction;
        int turns = Math.min(MAX_TURNS, (int) elapsed);

        for (int i = 0; i < turns; i++)
        {
            angle += wiggle * (random.nextFloat() - random.nextFloat());
        }

        return angle;
    }

    /**
     * Spreads a seed all over. The random of Java gives nearly the same first numbers to seeds that are close, as those of
     * two ticks in a row: a chance asked of it would come out the same for hundreds of ticks.
     */
    public static long scramble(long seed)
    {
        long value = (seed ^ seed >>> 30) * 0xBF58476D1CE4E5B9L;

        value = (value ^ value >>> 27) * 0x94D049BB133111EBL;

        return value ^ value >>> 31;
    }

    /** The chance of a splash in a tick while nothing bites yet: it grows as the end of the wait comes, as in the game. */
    public static float splashChance(float chance, FishPhase phase)
    {
        float left = phase.left();

        if (chance <= 0F || left < 0F)
        {
            return chance;
        }

        if (left < 20F)
        {
            return chance + (20F - left) * 0.05F;
        }

        if (left < 40F)
        {
            return chance + (40F - left) * 0.02F;
        }

        return left < 60F ? chance + (60F - left) * 0.01F : chance;
    }

    /**
     * How far down the bobber is since the bite: it goes under at once and then is tugged up and down.
     *
     * @param depth the deepest it goes, in blocks
     */
    public static float dip(float depth, FishPhase phase)
    {
        if (depth <= 0F || phase.state() != FishState.BITE)
        {
            return 0F;
        }

        float elapsed = phase.elapsed();

        if (elapsed < SINK)
        {
            return depth * elapsed / SINK;
        }

        int tick = (int) elapsed;
        float from = tug(tick);

        return depth * (from + (tug(tick + 1) - from) * (elapsed - tick));
    }

    private static float tug(int tick)
    {
        /* The first one is the bottom of the way down */
        return tick <= (int) SINK ? 1F : 0.45F + 0.55F * new Random(tick * 0x9E3779B97F4A7C15L).nextFloat();
    }
}
