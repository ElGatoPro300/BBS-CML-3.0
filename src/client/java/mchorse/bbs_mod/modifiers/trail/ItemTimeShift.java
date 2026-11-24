package mchorse.bbs_mod.modifiers.trail;

import java.util.function.Consumer;

/**
 * How far behind the present the animated items of a Trail copy show their own animation (a model block held in the hand, with a mob form
 * that moves its ears): set around the draw of a copy, read by the item renderer. A frozen copy has a delay that grows with time, so what
 * it holds stays at the instant it was left. Render thread only.
 */
public final class ItemTimeShift
{
    /** No frozen copy is being drawn. */
    public static final long NOT_FROZEN = Long.MIN_VALUE;

    private static float delay;
    private static long frozenKey = NOT_FROZEN;

    private ItemTimeShift()
    {
    }

    /** @return the delay that was set before, to give back to {@link #end} */
    public static float begin(float ticks)
    {
        float before = delay;

        delay = Math.max(0F, ticks);

        return before;
    }

    public static void end(float before)
    {
        delay = before;
    }

    /**
     * Marks the draw of a frozen copy: its animated items are drawn as a still snapshot of their own, one per copy (the key tells the copies
     * apart), instead of running behind the present.
     *
     * @return what to give back to {@link #endFrozen}
     */
    public static long beginFrozen(double copyTime)
    {
        long before = frozenKey;

        frozenKey = Math.round(copyTime * 20D);

        return before;
    }

    public static void endFrozen(long before)
    {
        frozenKey = before;
    }

    /**
     * Wraps a draw that runs later (a translucent item is queued until the frame is composed) so it sees the delay and the frozen copy it was
     * asked for, not the ones that are set when it finally runs.
     */
    public static <T> Consumer<T> carry(Consumer<T> body)
    {
        float carriedDelay = delay;
        long carriedKey = frozenKey;

        return (value) ->
        {
            float beforeDelay = delay;
            long beforeKey = frozenKey;

            delay = carriedDelay;
            frozenKey = carriedKey;

            try
            {
                body.accept(value);
            }
            finally
            {
                delay = beforeDelay;
                frozenKey = beforeKey;
            }
        };
    }

    /** The key of the frozen copy being drawn, or {@link #NOT_FROZEN}. */
    public static long frozenKey()
    {
        return frozenKey;
    }

    /** Ticks the items are drawn behind the present: 0 outside the draw of a copy. */
    public static float delay()
    {
        return delay;
    }
}
