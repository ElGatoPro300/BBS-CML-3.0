import mchorse.bbs_mod.modifiers.trail.TrailAxis;
import mchorse.bbs_mod.modifiers.trail.TrailThreshold;
import mchorse.bbs_mod.utils.interps.Interpolations;

/** Checks the minimum travel of a Trail: "Hide when still" works with or without a minimum distance. */
public class TrailThresholdCheck
{
    private static int failures;

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    private static TrailAxis still()
    {
        return new TrailAxis()
        {
            @Override
            public double value(double time)
            {
                return 5D;
            }

            @Override
            public double timeAt(double value, double notBefore, double now)
            {
                return now;
            }
        };
    }

    private static double factor(TrailThreshold threshold, TrailAxis path)
    {
        return threshold.factor(path, 0D, 100D, 95D, 1D, Interpolations.LINEAR, Interpolations.LINEAR);
    }

    public static void main(String[] args)
    {
        TrailAxis moving = TrailAxis.scaled(1D);

        check(factor(new TrailThreshold(1D, 0.25D, true), still()) == 0D, "a still form hides its copies with a minimum distance");
        check(factor(new TrailThreshold(0D, 0.25D, true), still()) == 0D, "a still form hides its copies with no minimum distance: the implicit one applies");
        check(factor(new TrailThreshold(0D, 0.25D, true), moving) == 1D, "a moving form shows them");
        check(factor(new TrailThreshold(0D, 0.25D, false), still()) == 1D, "with Hide when still off and no minimum, the threshold is off");
        check(factor(TrailThreshold.OFF, still()) == 1D && !TrailThreshold.OFF.isOn(), "the OFF threshold stays off");
        /* The separation an Array gives a copy counts as distance: a still form with copies set apart by 1.5 blocks shows them */
        TrailThreshold counted = new TrailThreshold(1D, 0.25D, true, true);

        check(counted.factor(still(), 0D, 100D, 95D, 1D, Interpolations.LINEAR, Interpolations.LINEAR, 0D) == 0D, "no separation: a still form hides its copies");
        check(counted.factor(still(), 0D, 100D, 95D, 1D, Interpolations.LINEAR, Interpolations.LINEAR, 1.5D) == 1D, "a separation beyond the minimum shows them");
        check(counted.factor(still(), 0D, 100D, 95D, 1D, Interpolations.LINEAR, Interpolations.LINEAR, 1.1D) > 0D, "a separation just over the minimum starts to show them");

        check(factor(new TrailThreshold(0D, 0.25D, true), null) == 1D, "without a path (a preview) nothing is hidden");
        check(factor(new TrailThreshold(1D, 0.25D, false), moving) == 1D, "without Hide when still the copies stay once the form has moved");

        if (failures > 0)
        {
            System.exit(1);
        }

        System.out.println("TrailThresholdCheck OK");
    }
}
