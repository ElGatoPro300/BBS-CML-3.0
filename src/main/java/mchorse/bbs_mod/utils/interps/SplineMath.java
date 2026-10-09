package mchorse.bbs_mod.utils.interps;

/** Four-sample splines. Legacy modes retain their CML 2 segment mathematics. */
public final class SplineMath
{
    public static double hermite(double a, double b, double outgoing, double incoming, double x)
    {
        double square = x * x;
        double cube = square * x;

        return (2D * cube - 3D * square + 1D) * a + (-2D * cube + 3D * square) * b
            + (cube - 2D * square + x) * outgoing + (cube - square) * incoming;
    }

    public static double akima(InterpContext context, boolean modified)
    {
        double left = context.a - context.a0;
        double middle = context.b - context.a;
        double right = context.b0 - context.b;
        double before = 2D * left - middle;
        double after = 2D * right - middle;
        double outgoing;
        double incoming;

        if (modified)
        {
            outgoing = tangent(left, middle, Math.abs(right - middle) + Math.abs(right + middle) / 2D,
                Math.abs(left - before) + Math.abs(left + before) / 2D);
            incoming = tangent(middle, right, Math.abs(after - right) + Math.abs(after + right) / 2D,
                Math.abs(middle - left) + Math.abs(middle + left) / 2D);
        }
        else
        {
            outgoing = tangent(left, middle, Math.abs(middle - left), Math.abs(before - left));
            incoming = tangent(middle, right, Math.abs(right - middle), Math.abs(middle - left));
        }

        return hermite(context.a, context.b, outgoing, incoming, context.x);
    }

    private static double tangent(double a, double b, double first, double second)
    {
        double total = first + second;

        return total < 1E-9D ? (a + b) / 2D : (first * a + second * b) / total;
    }

    public static double tcb(InterpContext context)
    {
        double tension = finite(context.args.v1, 0D);
        double continuity = finite(context.args.v2, 0D);
        double bias = finite(context.args.v3, 0D);
        double left = context.a - context.a0;
        double middle = context.b - context.a;
        double right = context.b0 - context.b;
        double outgoing = (1D - tension) * ((1D + continuity) * (1D + bias) * left
            + (1D - continuity) * (1D - bias) * middle) / 2D;
        double incoming = (1D - tension) * ((1D - continuity) * (1D + bias) * middle
            + (1D + continuity) * (1D - bias) * right) / 2D;

        return hermite(context.a, context.b, outgoing, incoming, context.x);
    }

    public static double nurbs(InterpContext context)
    {
        double x = context.x;
        double square = x * x;
        double cube = square * x;
        double a0 = context.isStart ? 2D * context.a - context.b : context.a0;
        double b0 = context.isEnd ? 2D * context.b - context.a : context.b0;
        double w0 = weight(context.w0);
        double w1 = weight(context.w1);
        double w2 = weight(context.w2);
        double w3 = weight(context.w3);
        double scale = Math.max(Math.max(w0, w1), Math.max(w2, w3));
        double n0 = (1D - 3D * x + 3D * square - cube) * (w0 / scale);
        double n1 = (4D - 6D * square + 3D * cube) * (w1 / scale);
        double n2 = (1D + 3D * x + 3D * square - 3D * cube) * (w2 / scale);
        double n3 = cube * (w3 / scale);
        double total = n0 + n1 + n2 + n3;

        return Math.abs(total) < 1E-12D ? context.a : (n0 * a0 + n1 * context.a + n2 * context.b + n3 * b0) / total;
    }

    public static double monotone(InterpContext context)
    {
        double left = context.a - context.a0;
        double middle = context.b - context.a;
        double right = context.b0 - context.b;
        double outgoing = monotoneTangent(left, middle);
        double incoming = monotoneTangent(middle, right);

        return hermite(context.a, context.b, outgoing, incoming, context.x);
    }

    private static double monotoneTangent(double a, double b)
    {
        if (a == 0D || b == 0D || Math.signum(a) != Math.signum(b))
        {
            return 0D;
        }

        return 2D / (1D / a + 1D / b);
    }

    public static double weight(double value)
    {
        return Double.isFinite(value) && value > 0D ? value : 1D;
    }

    private static double finite(double value, double fallback)
    {
        return Double.isFinite(value) ? value : fallback;
    }

    private SplineMath()
    {}
}
