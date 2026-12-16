package mchorse.bbs_mod.film.capture.nbt;

import java.util.List;

/**
 * How long ago a mob took the pose it holds at a tick of the film. Mobs such as the camel keep the world time of the
 * change ({@code LastPoseTick}, negative while sitting) and play the change while it is recent, so a film has to count
 * that time from its own keyframes instead of repeating the recorded one.
 */
public final class PoseStart
{
    /** The NBT key with the world time of the last change of pose. */
    public static final String KEY = "LastPoseTick";
    /** Long enough ago for every change of pose to be over. */
    public static final long SETTLED = 200L;

    private PoseStart()
    {}

    /**
     * @param ticks   the ticks of the keyframes of the key, in order
     * @param sitting whether the value of each of them says the mob sits
     * @return the ticks since the pose changed; {@link #SETTLED} when it did not change in the film up to that tick
     */
    public static long elapsed(List<Float> ticks, List<Boolean> sitting, float tick)
    {
        int current = -1;

        while (current + 1 < ticks.size() && ticks.get(current + 1) <= tick)
        {
            current += 1;
        }

        if (current < 0)
        {
            return SETTLED;
        }

        int start = current;

        while (start > 0 && sitting.get(start - 1).equals(sitting.get(current)))
        {
            start -= 1;
        }

        /* The first keyframe is how the mob was when the take began, not a change */
        return start == 0 ? SETTLED : Math.min(SETTLED, (long) (tick - ticks.get(start)));
    }
}
