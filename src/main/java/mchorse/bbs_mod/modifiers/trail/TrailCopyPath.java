package mchorse.bbs_mod.modifiers.trail;

import java.util.function.DoubleFunction;

/**
 * The path-length axis of one copy of an Array that a Trail follows: the form moving, plus the place of the copy
 * around it. The axis only covers the window the Trail reads (from {@code start}), so it is built again for every plan
 * and follows the keys of the objects the Array points to without a cache to invalidate. Zero-UI.
 */
public final class TrailCopyPath
{
    private TrailCopyPath()
    {
    }

    /**
     * @param position      the world position of the form at a time; a fourth value, when it has one, is its body yaw in degrees
     * @param offset        the place of the copy relative to the form at a time
     * @param local         whether the offset is in the frame of the form: it is turned by the yaw of the form, as the entity matrix does
     * @param start         first time the axis covers
     * @param breakDistance steps longer than this are cuts; at most 0 disables the check
     */
    public static TrailAxis axis(DoubleFunction<double[]> position, DoubleFunction<double[]> offset, boolean local, double start, double breakDistance)
    {
        return new TrailLazyAxis(start, TrailFilmAxes.STEP, (t) -> true, (t, step) ->
        {
            double[] from = position.apply(t);
            double[] to = position.apply(t + step);
            double[] a = place(position, offset, local, t);
            double[] b = place(position, offset, local, t + step);

            return TrailPath.increment(to[0] + b[0] - from[0] - a[0], to[1] + b[1] - from[1] - a[1], to[2] + b[2] - from[2] - a[2], breakDistance);
        }, 0D);
    }

    /** The offset of the copy in the world axes at a time. */
    private static double[] place(DoubleFunction<double[]> position, DoubleFunction<double[]> offset, boolean local, double time)
    {
        double[] move = offset.apply(time);

        if (!local)
        {
            return move;
        }

        double[] at = position.apply(time);
        double turn = Math.toRadians(-(at.length > 3 ? at[3] : 0D));
        double cos = Math.cos(turn);
        double sin = Math.sin(turn);

        /* The rotation about Y the matrix of the entity applies (rotateY of the negative body yaw) */
        return new double[] {cos * move[0] + sin * move[2], move[1], -sin * move[0] + cos * move[2]};
    }
}
