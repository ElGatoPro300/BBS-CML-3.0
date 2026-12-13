package mchorse.bbs_mod.modifiers.rope;

import java.util.function.Function;

/**
 * The brief change between the two kinds of destination, like the snap of a bobber that hooks
 * something: how far it has gone is measured from the tick the keyed mode last changed.
 */
public final class RopeBlend
{
    private RopeBlend()
    {}

    /**
     * How far the change to the mode of this tick has gone, from 0 (just changed) to 1 (done, or
     * nothing changed lately).
     *
     * @param modeAt the destination mode at a tick
     * @param ticks  how long a change takes; 0 for no blend
     */
    public static float progress(Function<Float, RopeDestination> modeAt, float tick, float ticks)
    {
        if (ticks <= 0F)
        {
            return 1F;
        }

        RopeDestination now = modeAt.apply(tick);
        float whole = (float) Math.floor(tick);

        /* Keys are on whole ticks: the change happened on the first one that has the mode of now */
        for (int back = 0; back <= (int) Math.ceil(ticks); back++)
        {
            float changed = whole - back;

            if (changed <= 0F)
            {
                break;
            }

            if (modeAt.apply(changed - 1F) != now)
            {
                return Math.max(0F, Math.min(1F, (tick - changed) / ticks));
            }
        }

        return 1F;
    }
}
