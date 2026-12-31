package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.forms.path.PathSpline;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Puts the joints of a chain over a smooth curve that goes through some points, the first one where the chain starts. The bones keep their
 * length, so the chain can end before the curve or go on straight after it; or they change it to end where it ends.
 */
public final class CurveChainSolver
{
    /** The pieces between two points. */
    private static final int DETAIL = 16;
    private static final float EPS = 1.0e-5F;

    /** The curve, as straight pieces, and how far along it each one starts. */
    private final List<Vector3f> curve = new ArrayList<>();
    private final Vector3f end = new Vector3f();
    private float length;

    public CurveChainSolver(List<Vector3f> points)
    {
        List<Vector3f> distinct = new ArrayList<>();

        for (Vector3f point : points)
        {
            if (distinct.isEmpty() || distinct.get(distinct.size() - 1).distance(point) > EPS)
            {
                distinct.add(point);
            }
        }

        if (distinct.size() < 2)
        {
            return;
        }

        int last = distinct.size() - 1;

        for (int i = 0; i < last; i++)
        {
            Vector3f a = distinct.get(i);
            Vector3f b = distinct.get(i + 1);
            Vector3f before = i == 0 ? null : distinct.get(i - 1);
            Vector3f after = i + 1 == last ? null : distinct.get(i + 2);

            for (int j = 0; j < DETAIL; j++)
            {
                this.curve.add(getPoint(before, a, b, after, j / (float) DETAIL));
            }
        }

        this.curve.add(new Vector3f(distinct.get(last)));

        for (int i = 1; i < this.curve.size(); i++)
        {
            this.length += this.curve.get(i).distance(this.curve.get(i - 1));
        }

        this.curve.get(this.curve.size() - 1).sub(this.curve.get(this.curve.size() - 2), this.end).normalize();
    }

    private static Vector3f getPoint(Vector3f a, Vector3f b, Vector3f c, Vector3f d, float x)
    {
        float[] weights = PathSpline.getWeights(a, b, c, d, x);
        Vector3f point = new Vector3f(b).mul(weights[1]).fma(weights[2], c);

        if (a != null)
        {
            point.fma(weights[0], a);
        }

        return d == null ? point : point.fma(weights[3], d);
    }

    /** Whether the points are not all in the same place. */
    public boolean hasCurve()
    {
        return this.length > EPS;
    }

    /** The curve as straight pieces, to draw it. */
    public List<Vector3f> getCurve()
    {
        return this.curve;
    }

    /** @return the place of every joint when the bones keep their length */
    public List<Vector3f> solve(float[] lengths)
    {
        List<Vector3f> joints = new ArrayList<>(lengths.length + 1);
        Vector3f place = new Vector3f(this.curve.get(0));
        int piece = 1;

        joints.add(new Vector3f(place));

        for (float bone : lengths)
        {
            Vector3f from = new Vector3f(place);

            /* The first place of the curve from here on that is as far as the bone is long */
            while (piece < this.curve.size() && this.curve.get(piece).distance(place) < bone)
            {
                from.set(this.curve.get(piece));
                piece += 1;
            }

            Vector3f way = piece < this.curve.size() ? new Vector3f(this.curve.get(piece)).sub(from) : new Vector3f(this.end);

            if (way.lengthSquared() > 0F)
            {
                way.normalize();
            }

            float along = getExit(new Vector3f(from).sub(place), way, bone);

            place.set(from).fma(along, way);
            joints.add(new Vector3f(place));
        }

        return joints;
    }

    /** @return the place of every joint when the bones change their length to end where the curve does: each takes the part of it that it is of the chain */
    public List<Vector3f> stretch(float[] lengths)
    {
        List<Vector3f> joints = new ArrayList<>(lengths.length + 1);
        float total = 0F;
        float along = 0F;
        float start = 0F;
        int piece = 1;

        for (float bone : lengths)
        {
            total += bone;
        }

        joints.add(new Vector3f(this.curve.get(0)));

        for (float bone : lengths)
        {
            along += total > 0F ? bone / total * this.length : 0F;

            float size = this.curve.get(piece).distance(this.curve.get(piece - 1));

            while (piece < this.curve.size() - 1 && start + size < along)
            {
                start += size;
                piece += 1;
                size = this.curve.get(piece).distance(this.curve.get(piece - 1));
            }

            joints.add(new Vector3f(this.curve.get(piece - 1)).lerp(this.curve.get(piece), size > 0F ? Math.min(1F, (along - start) / size) : 1F));
        }

        return joints;
    }

    /** How far to go from a place inside a ball around the origin to leave it. */
    private static float getExit(Vector3f from, Vector3f way, float radius)
    {
        float b = from.dot(way);

        return Math.max(0F, -b + (float) Math.sqrt(Math.max(0F, b * b - from.lengthSquared() + radius * radius)));
    }
}
