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

    /**
     * Where the joints of a chain are.
     *
     * @param along how far along the curve each one is, from 0 to 1
     */
    public record Joints(List<Vector3f> places, List<Float> along)
    {
        private Joints()
        {
            this(new ArrayList<>(), new ArrayList<>());
        }

        private void add(Vector3f place, float along)
        {
            this.places.add(new Vector3f(place));
            this.along.add(along);
        }

        /** How far along the middle of a bone is. */
        public float getMiddle(int bone)
        {
            return (this.along.get(bone) + this.along.get(bone + 1)) / 2F;
        }
    }

    /** The curve, as straight pieces. */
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
        this.measure();
    }

    /** @param samples a curve that is made already, as straight pieces */
    public static CurveChainSolver along(List<Vector3f> samples)
    {
        CurveChainSolver solver = new CurveChainSolver(List.of());

        for (Vector3f sample : samples)
        {
            if (solver.curve.isEmpty() || solver.curve.get(solver.curve.size() - 1).distance(sample) > EPS)
            {
                solver.curve.add(new Vector3f(sample));
            }
        }

        if (solver.curve.size() > 1)
        {
            solver.measure();
        }

        return solver;
    }

    private void measure()
    {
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
        return this.solveJoints(lengths).places();
    }

    /** The same with how far along each joint is. */
    public Joints solveJoints(float[] lengths)
    {
        Joints joints = new Joints();
        /* How far along the curve the piece starts that the place is in */
        float start = 0F;
        Vector3f place = new Vector3f(this.curve.get(0));
        int piece = 1;

        joints.add(place, 0F);

        for (float bone : lengths)
        {
            Vector3f from = new Vector3f(place);

            /* The first place of the curve from here on that is as far as the bone is long */
            while (piece < this.curve.size() && this.curve.get(piece).distance(place) < bone)
            {
                from.set(this.curve.get(piece));
                start += this.curve.get(piece).distance(this.curve.get(piece - 1));
                piece += 1;
            }

            Vector3f way = piece < this.curve.size() ? new Vector3f(this.curve.get(piece)).sub(from) : new Vector3f(this.end);

            if (way.lengthSquared() > 0F)
            {
                way.normalize();
            }

            float along = getExit(new Vector3f(from).sub(place), way, bone);

            place.set(from).fma(along, way);
            joints.add(place, piece < this.curve.size() ? Math.min(1F, (start + place.distance(this.curve.get(piece - 1))) / this.length) : 1F);
        }

        return joints;
    }

    /** @return the place of every joint when the bones change their length to end where the curve does: each takes the part of it that it is of the chain */
    public List<Vector3f> stretch(float[] lengths)
    {
        return this.stretchJoints(lengths).places();
    }

    /** The same with how far along each joint is. */
    public Joints stretchJoints(float[] lengths)
    {
        Joints joints = new Joints();
        float total = 0F;
        float along = 0F;
        float start = 0F;
        int piece = 1;

        for (float bone : lengths)
        {
            total += bone;
        }

        joints.add(this.curve.get(0), 0F);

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

            joints.add(new Vector3f(this.curve.get(piece - 1)).lerp(this.curve.get(piece), size > 0F ? Math.min(1F, (along - start) / size) : 1F), Math.min(1F, along / this.length));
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
