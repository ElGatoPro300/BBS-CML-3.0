package mchorse.bbs_mod.modifiers.trail;

import java.util.List;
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
     * @param form          where the form is at a time
     * @param places        the places of the copy relative to the form; a local one is turned as the form is
     * @param active        when the Trail is on: the path does not grow while it is off, so nothing is left behind there
     * @param start         first time the axis covers
     * @param breakDistance steps longer than this are cuts; at most 0 disables the check
     */
    public static TrailAxis axis(CopyEnvironment.FormPath form, List<CopyNesting.Place> places, DoublePredicate active, double start, double breakDistance)
    {
        return new TrailLazyAxis(start, TrailFilmAxes.STEP, active, (t, step) ->
        {
            double[] from = place(form.at(t), places, t);
            double[] to = place(form.at(t + step), places, t + step);

            return TrailPath.increment(to[0] - from[0], to[1] - from[1], to[2] - from[2], breakDistance);
        }, 0D);
    }

    /** Where the copy is at a time, in the world. */
    private static double[] place(CopyEnvironment.FormPlace form, List<CopyNesting.Place> places, double time)
    {
        double[] sum = {form.x(), form.y(), form.z()};

        for (CopyNesting.Place place : places)
        {
            double[] move = place.at(time);

            if (place.local())
            {
                move = form.toWorld(move[0], move[1], move[2]);
            }

            sum[0] += move[0];
            sum[1] += move[1];
            sum[2] += move[2];
        }

        return sum;
    }
}
