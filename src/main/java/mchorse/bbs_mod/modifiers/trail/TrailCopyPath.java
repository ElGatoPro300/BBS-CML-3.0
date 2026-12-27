package mchorse.bbs_mod.modifiers.trail;

import java.util.List;
import java.util.function.DoubleFunction;
import java.util.function.DoublePredicate;

/**
 * The path-length axis of one copy a Trail follows: the form moving, plus the places the generators after the Trail give that copy
 * around it. Zero-UI.
 */
public final class TrailCopyPath
{
    private TrailCopyPath()
    {
    }

    /**
     * @param position      the world position of the form at a time; a fourth value, when it has one, is its body yaw in degrees
     * @param places        the places of the copy relative to the form; a local one is turned by the yaw of the form, as the entity matrix does
     * @param active        when the Trail is on: the path does not grow while it is off, so nothing is left behind there
     * @param start         first time the axis covers
     * @param breakDistance steps longer than this are cuts; at most 0 disables the check
     */
    public static TrailAxis axis(DoubleFunction<double[]> position, List<CopyNesting.Place> places, DoublePredicate active, double start, double breakDistance)
    {
        return new TrailLazyAxis(start, TrailFilmAxes.STEP, active, (t, step) ->
        {
            double[] from = position.apply(t);
            double[] to = position.apply(t + step);
            double[] a = place(from, places, t);
            double[] b = place(to, places, t + step);

            return TrailPath.increment(to[0] + b[0] - from[0] - a[0], to[1] + b[1] - from[1] - a[1], to[2] + b[2] - from[2] - a[2], breakDistance);
        }, 0D);
    }

    /** How far the copy is from the form at a time, in the world axes. */
    private static double[] place(double[] form, List<CopyNesting.Place> places, double time)
    {
        double[] sum = new double[3];

        for (CopyNesting.Place place : places)
        {
            double[] move = place.at(time);
            double x = move[0];
            double z = move[2];

            if (place.local())
            {
                double turn = Math.toRadians(-(form.length > 3 ? form[3] : 0D));
                double cos = Math.cos(turn);
                double sin = Math.sin(turn);

                /* The rotation about Y the matrix of the entity applies (rotateY of the negative body yaw) */
                x = cos * move[0] + sin * move[2];
                z = -sin * move[0] + cos * move[2];
            }

            sum[0] += x;
            sum[1] += move[1];
            sum[2] += z;
        }

        return sum;
    }
}
