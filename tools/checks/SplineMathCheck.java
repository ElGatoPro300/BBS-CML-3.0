import mchorse.bbs_mod.utils.interps.InterpContext;
import mchorse.bbs_mod.utils.interps.SplineMath;

/** Pure checks for restored segment math, rational weights and safe authoring. */
public final class SplineMathCheck
{
    private static int checks;

    public static void main(String[] args)
    {
        for (int i = 0; i <= 100; i++)
        {
            double x = i / 100D;
            InterpContext line = new InterpContext().set(-2D, 0D, 2D, 4D, x);
            near(SplineMath.akima(line, false), 2D * x);
            near(SplineMath.akima(line, true), 2D * x);
            near(SplineMath.tcb(line), 2D * x);
            near(SplineMath.nurbs(line), 2D * x);
            near(SplineMath.monotone(line), 2D * x);
            InterpContext peak = new InterpContext().set(0D, 1D, 0D, 1D, x);
            double value = SplineMath.monotone(peak);
            check(value >= 0D && value <= 1D);
            InterpContext plateau = new InterpContext().set(-100D, 1D, 1D, 100D, x);
            near(SplineMath.monotone(plateau), 1D);
        }

        InterpContext context = new InterpContext().set(-3D, 2D, 7D, -1D, 0.25D);
        /* CML 2 reference: tangent at A=5; at B=5, since the outgoing slope weight is zero. */
        near(SplineMath.akima(context, false), SplineMath.hermite(2D, 7D, 5D, 5D, 0.25D));
        context.extra(1D, 0D, 0D, 0D);
        near(SplineMath.tcb(context), SplineMath.hermite(2D, 7D, 0D, 0D, 0.25D));
        context.weights(1E300D, 2E300D, 3E300D, 4E300D);
        check(Double.isFinite(SplineMath.nurbs(context)));
        context.weights(Double.NaN, -1D, 0D, Double.POSITIVE_INFINITY);
        check(Double.isFinite(SplineMath.nurbs(context)));
        context.set(0D, 0D, 2D, 2D, 0D).setBoundary(true, true);
        near(SplineMath.nurbs(context), 0D);
        context.x = 1D;
        near(SplineMath.nurbs(context), 2D);
        System.out.println("PASS: " + checks + " spline checks");
    }

    private static void near(double actual, double expected)
    {
        check(Math.abs(actual - expected) < 1E-9D);
    }

    private static void check(boolean condition)
    {
        checks++;

        if (!condition)
        {
            throw new AssertionError("Spline check " + checks);
        }
    }
}
