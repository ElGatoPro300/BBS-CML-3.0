package mchorse.bbs_mod.rendering.soft;

import java.util.Comparator;

/**
 * The one back-to-front order of soft draws: lower render depth first, inside
 * the same render depth the farthest first (so nearer draws depth-test against
 * what is already in the buffer), then the tie-break.
 */
public final class SoftSortOrder
{
    private static final Comparator<SoftSortKey> ORDER = Comparator
        .comparingDouble(SoftSortKey::renderDepth)
        .thenComparing((a, b) -> Double.compare(b.distanceSq(), a.distanceSq()))
        .thenComparingInt(SoftSortKey::tieBreak);

    private SoftSortOrder()
    {}

    public static Comparator<SoftSortKey> comparator()
    {
        return ORDER;
    }
}
