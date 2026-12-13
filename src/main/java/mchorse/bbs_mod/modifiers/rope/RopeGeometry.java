package mchorse.bbs_mod.modifiers.rope;

/**
 * The points of a rope. Like the game, a rope is measured from its destination (the leashed mob,
 * the bobber) to whoever holds it: the curves are not symmetric, so the order of the ends matters.
 */
public final class RopeGeometry
{
    private RopeGeometry()
    {}

    /** How many pieces to draw: the ones asked for, else the ones of the curve; a straight thread is one. */
    public static int segments(RopeCurve curve, RopeStyle style, int asked, float extraSag)
    {
        if (curve == RopeCurve.STRAIGHT && style == RopeStyle.THREAD && extraSag == 0F)
        {
            return 1;
        }

        return asked > 0 ? asked : curve.segments;
    }

    /**
     * The points from the destination to the holder, as offsets from the destination: three
     * numbers each, {@code segments + 1} of them.
     *
     * @param dx       the holder minus the destination, and the same for {@code dy} and {@code dz}
     * @param extraSag how far the middle hangs on top of the curve, in blocks
     */
    public static double[] points(RopeCurve curve, double dx, double dy, double dz, int segments, double extraSag)
    {
        int count = Math.max(1, segments);
        double[] points = new double[(count + 1) * 3];

        for (int i = 0; i <= count; i++)
        {
            double f = i / (double) count;

            points[i * 3] = dx * f;
            points[i * 3 + 1] = height(curve, dy, f) - 4D * extraSag * f * (1D - f);
            points[i * 3 + 2] = dz * f;
        }

        return points;
    }

    /** The height of the curve at a fraction of the way, as the game computes it. */
    private static double height(RopeCurve curve, double dy, double f)
    {
        return switch (curve)
        {
            case LEASH -> dy > 0D ? dy * f * f : dy - dy * (1D - f) * (1D - f);
            case FISHING -> dy * (f * f + f) * 0.5D;
            case STRAIGHT -> dy * f;
        };
    }
}
