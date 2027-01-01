package mchorse.bbs_mod.forms.path;

import org.joml.Vector3f;

/** The curve of Catmull and Rom with the centripetal spacing: it goes through its points, and makes no loops where they are near each other. */
public final class PathSpline
{
    private static final float EPS = 1.0e-5F;

    private PathSpline()
    {}

    /**
     * How much each of four points in a row counts at a place between the second and the third one, which cannot be together.
     * One at an end that is together with its neighbour, or is {@code null}, goes straight on.
     *
     * @param x from 0 to 1
     */
    public static float[] getWeights(Vector3f a, Vector3f b, Vector3f c, Vector3f d, float x)
    {
        boolean start = a == null || a.distance(b) <= EPS;
        boolean end = d == null || d.distance(c) <= EPS;
        float middle = (float) Math.sqrt(b.distance(c));
        float t1 = start ? middle : (float) Math.sqrt(a.distance(b));
        float t2 = t1 + middle;
        float t3 = t2 + (end ? middle : (float) Math.sqrt(c.distance(d)));
        float t = t1 + middle * x;

        float ab = t / t1;
        float cd = (t - t2) / (t3 - t2);
        float abc = t / t2;
        float bcd = (t - t1) / (t3 - t1);

        float[] weights = new float[4];

        weights[0] = (1F - x) * (1F - abc) * (1F - ab);
        weights[1] = (1F - x) * ((1F - abc) * ab + abc * (1F - x)) + x * (1F - bcd) * (1F - x);
        weights[2] = (1F - x) * abc * x + x * ((1F - bcd) * x + bcd * (1F - cd));
        weights[3] = x * bcd * cd;

        /* Straight on is as far on the other side: 2b - c, and 2c - b */
        if (start)
        {
            weights[1] += weights[0] * 2F;
            weights[2] -= weights[0];
            weights[0] = 0F;
        }

        if (end)
        {
            weights[2] += weights[3] * 2F;
            weights[1] -= weights[3];
            weights[3] = 0F;
        }

        return weights;
    }

    /** @param detail how many samples each piece has; the points are among them */
    static float[][] create(float[][] control, boolean closed, int detail)
    {
        int count = control.length;
        int pieces = closed ? count : count - 1;
        float[][] samples = new float[pieces * detail + 1][];

        for (int i = 0; i < pieces; i++)
        {
            float[] a = closed || i > 0 ? control[(i + count - 1) % count] : null;
            float[] b = control[i];
            float[] c = control[(i + 1) % count];
            float[] d = closed || i + 2 < count ? control[(i + 2) % count] : null;

            for (int j = 0; j < detail; j++)
            {
                samples[i * detail + j] = j == 0 ? b.clone() : sample(a, b, c, d, j / (float) detail);
            }
        }

        samples[samples.length - 1] = control[closed ? 0 : count - 1].clone();

        return samples;
    }

    /** A place between two points, given the ones next to them, which can be {@code null}. */
    static float[] sample(float[] a, float[] b, float[] c, float[] d, float x)
    {
        Vector3f from = getPlace(b);
        Vector3f to = getPlace(c);

        if (from.distance(to) <= EPS)
        {
            return PathCurve.createPoint(b[0], b[1], b[2], between(b, c, PathCurve.ANGLE, x), between(b, c, PathCurve.SCALE, x));
        }

        float[] weights = getWeights(a == null ? null : getPlace(a), from, to, d == null ? null : getPlace(d), x);
        float[] sum = new float[PathCurve.SCALE + 1];

        for (int i = 0; i < sum.length; i++)
        {
            sum[i] = b[i] * weights[1] + c[i] * weights[2] + (a == null ? 0F : a[i] * weights[0]) + (d == null ? 0F : d[i] * weights[3]);
        }

        /* A curve goes a bit further than its points, and the size of something could end up below zero */
        return PathCurve.createPoint(sum[0], sum[1], sum[2], hold(sum, b, c, PathCurve.ANGLE), hold(sum, b, c, PathCurve.SCALE));
    }

    private static float hold(float[] value, float[] from, float[] to, int index)
    {
        return Math.max(Math.min(from[index], to[index]), Math.min(Math.max(from[index], to[index]), value[index]));
    }

    private static float between(float[] from, float[] to, int index, float x)
    {
        return from[index] + (to[index] - from[index]) * x;
    }

    private static Vector3f getPlace(float[] point)
    {
        return new Vector3f(point[0], point[1], point[2]);
    }
}
