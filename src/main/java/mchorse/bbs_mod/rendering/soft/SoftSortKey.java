package mchorse.bbs_mod.rendering.soft;

/**
 * Where a soft draw sits in the back-to-front order.
 *
 * @param renderDepth the film render depth: lower values are drawn first
 * @param distanceSq  distance-like value inside the same render depth: larger is farther, drawn first
 * @param tieBreak    last resort between equal keys: lower values are drawn first (an older Trail copy, for example)
 */
public record SoftSortKey(double renderDepth, double distanceSq, int tieBreak)
{
    private static final double PARALLEL_EPSILON = 1.0E-9D;

    public static SoftSortKey of(double renderDepth, double distanceSq)
    {
        return new SoftSortKey(renderDepth, distanceSq, 0);
    }

    public SoftSortKey withTieBreak(int tieBreak)
    {
        return new SoftSortKey(this.renderDepth, this.distanceSq, tieBreak);
    }

    /** Squared length of a vector from the camera to the draw root. */
    public static double lengthSq(double x, double y, double z)
    {
        return x * x + y * y + z * z;
    }

    /**
     * Depth of a world point along the camera look direction, as used for film
     * entities where relative stacks and signs of z are not reliable. A larger
     * value is farther. {@code look} does not need to be normalized.
     */
    public static double lookDepth(double px, double py, double pz, double cx, double cy, double cz, double lx, double ly, double lz)
    {
        return (px - cx) * lx + (py - cy) * ly + (pz - cz) * lz;
    }

    /**
     * Look depth of a parallelogram face (a billboard quad): the point where the
     * look ray from the camera crosses the face, clamped to the face. When the
     * ray is parallel to the face the point of the face closest to the camera is
     * used instead. The face is {@code o + s * u + t * v} with {@code s, t} in 0..1.
     *
     * @param o  corner of the face
     * @param u  first edge
     * @param v  second edge
     * @param c  camera position
     * @param l  look direction
     */
    public static double faceLookDepth(double[] o, double[] u, double[] v, double[] c, double[] l)
    {
        double[] hit = faceHit(o, u, v, c, l);

        return lookDepth(hit[0], hit[1], hit[2], c[0], c[1], c[2], l[0], l[1], l[2]);
    }

    /**
     * Squared distance from the camera to the same face point as
     * {@link #faceLookDepth}, pulled {@code nearBias} toward the camera so a
     * soft mesh nearly coplanar with the face is drawn before it. Unlike the
     * look depth it is comparable with the key of a model root, so a billboard
     * and a model sort against each other.
     */
    public static double faceDistanceSq(double[] o, double[] u, double[] v, double[] c, double[] l, double nearBias)
    {
        double[] hit = faceHit(o, u, v, c, l);
        double dx = hit[0] - c[0];
        double dy = hit[1] - c[1];
        double dz = hit[2] - c[2];
        double length = Math.sqrt(lengthSq(dx, dy, dz));

        if (length > 1.0E-6D)
        {
            double scale = Math.max(0D, length - nearBias) / length;

            dx *= scale;
            dy *= scale;
            dz *= scale;
        }

        return lengthSq(dx, dy, dz);
    }

    /** The point of the face the look ray reaches, clamped to the face. */
    private static double[] faceHit(double[] o, double[] u, double[] v, double[] c, double[] l)
    {
        double[] normal = cross(u, v);
        double denominator = dot(normal, l);
        double s;
        double t;

        if (Math.abs(denominator) > PARALLEL_EPSILON)
        {
            double along = dot(normal, new double[] {o[0] - c[0], o[1] - c[1], o[2] - c[2]}) / denominator;
            double[] hit = {c[0] + l[0] * along - o[0], c[1] + l[1] * along - o[1], c[2] + l[2] * along - o[2]};

            s = project(hit, u);
            t = project(hit, v);
        }
        else
        {
            double[] toCamera = {c[0] - o[0], c[1] - o[1], c[2] - o[2]};

            s = project(toCamera, u);
            t = project(toCamera, v);
        }

        s = clamp01(s);
        t = clamp01(t);

        return new double[] {o[0] + u[0] * s + v[0] * t, o[1] + u[1] * s + v[1] * t, o[2] + u[2] * s + v[2] * t};
    }

    private static double project(double[] point, double[] edge)
    {
        double length = dot(edge, edge);

        return length < PARALLEL_EPSILON ? 0D : dot(point, edge) / length;
    }

    private static double clamp01(double value)
    {
        return value < 0D ? 0D : Math.min(value, 1D);
    }

    private static double dot(double[] a, double[] b)
    {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static double[] cross(double[] a, double[] b)
    {
        return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }
}
