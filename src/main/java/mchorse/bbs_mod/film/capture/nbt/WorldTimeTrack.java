package mchorse.bbs_mod.film.capture.nbt;

import java.util.List;

/**
 * A track whose numbers say when something happened in the world, as the {@code LastPoseTick} of a camel (negative
 * while sitting). A mob plays such a change while it is recent, so a film has to count the time from its own keyframes
 * instead of repeating the recorded one.
 */
public final class WorldTimeTrack
{
    /** Long enough ago for what the number started to be over. */
    public static final long SETTLED = 1200L;
    /** How far apart two numbers of one event can be: a time the server corrects a tick later is not a new one. */
    private static final long SAME_EVENT = 20L;
    /** How far from the world time a number read by the capture can be: the NBT is read up to a second late. */
    private static final long NEAR_NOW = 40L;

    private WorldTimeTrack()
    {}

    /** Whether the track holds a world time unless the replay says otherwise. */
    public static boolean isByDefault(String trackId)
    {
        return NbtTrackId.of("LastPoseTick").equals(trackId);
    }

    /**
     * Whether a number that changes during a take looks like the time of something that just happened: it says the
     * world time of now, with either sign, and it jumped there (a clock that only goes on does not). A world too young
     * has times that an ordinary number could be, so nothing is taken for one there.
     */
    public static boolean looksLikeOne(long previous, long value, long worldTime)
    {
        return worldTime >= SETTLED && Math.abs(Math.abs(value) - worldTime) <= NEAR_NOW && !isSameEvent(previous, value);
    }

    /**
     * @param ticks  the ticks of the keyframes of the track, in order
     * @param values the number of each of them
     * @return the ticks since what the number at that tick says; {@link #SETTLED} when it did not happen in the film
     */
    public static long elapsed(List<Float> ticks, List<Long> values, float tick)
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

        while (start > 0 && isSameEvent(values.get(start - 1), values.get(start)))
        {
            start -= 1;
        }

        /* The first keyframe is how the mob was when the take began, not something that happened in it */
        return start == 0 ? SETTLED : Math.min(SETTLED, (long) (tick - ticks.get(start)));
    }

    private static boolean isSameEvent(long first, long second)
    {
        return (first < 0L) == (second < 0L) && Math.abs(Math.abs(first) - Math.abs(second)) <= SAME_EVENT;
    }
}
