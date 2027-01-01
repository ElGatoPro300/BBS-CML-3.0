package mchorse.bbs_mod.forms.path;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The curve that some points make: a list of samples, each one with where the curve goes and which side is up.
 * {@link PathCurveKind} says how it goes from point to point.
 */
public class PathCurve
{
    public static final int ANGLE = 3;
    public static final int SCALE = 4;
    protected static final int TANGENT = 5;
    protected static final int NORMAL = 8;
    /** The place, the angle, the scale, the tangent and the normal of a point. */
    private static final int SIZE = 11;
    private static final float MEASURE = 0.05F;
    /** How long the side that is left of the up axis has to be to be used, near a vertical curve it has no meaning. */
    private static final float STEEP = 0.05F;
    private static final Vector3f UNKNOWN = new Vector3f();

    protected final float[][] points;
    /** As Mine-imator measures it, which is a bit longer than going from sample to sample. */
    protected final float length;
    /** How far along each sample is. The samples of a smooth curve are not at the same distance from each other. */
    private final float[] distances;
    /** Where among the points of the path each sample is: 1.5 is halfway from the second one to the third one. */
    private final float[] marks;

    private final float[][] control;
    private final boolean closed;
    private final PathCurveKind kind;
    private final boolean upright;

    /** A point from its place, its turn around the curve in degrees and its scale. */
    public static float[] createPoint(double x, double y, double z, double angle, double scale)
    {
        float[] point = new float[SIZE];

        point[0] = (float) x;
        point[1] = (float) y;
        point[2] = (float) z;
        point[ANGLE] = (float) angle;
        point[SCALE] = (float) scale;

        return point;
    }

    public static PathCurve create(PathPoints points, boolean closed, PathCurveKind kind, int detail, boolean upright)
    {
        return new PathCurve(points.toControl(), closed, kind, detail, upright, kind == PathCurveKind.BEZIER ? PathHandles.sample(points, closed, Math.max(1, detail)) : null);
    }

    /** A Bezier curve needs the handles of its points: without them it is the one through the points. */
    public PathCurve(float[][] control, boolean closed, PathCurveKind kind, double detail, boolean upright)
    {
        this(control, closed, kind, detail, upright, null);
    }

    /**
     * @param control at least two points
     * @param detail how many samples each piece has
     * @param upright whether what goes along keeps its head up, instead of turning with the curve as little as it can
     * @param sampled the samples of a curve that is known already, or {@code null}
     */
    private PathCurve(float[][] control, boolean closed, PathCurveKind kind, double detail, boolean upright, float[][] sampled)
    {
        this.control = control;
        this.closed = closed;
        this.kind = kind;
        this.upright = upright;

        if (kind == PathCurveKind.THROUGH || kind == PathCurveKind.BEZIER)
        {
            int samples = Math.max(1, (int) detail);

            this.points = sampled == null ? PathSpline.create(control, closed, samples) : sampled;
            this.marks = new float[this.points.length];

            for (int i = 0; i < this.marks.length; i++)
            {
                this.marks[i] = i / (float) samples;
            }

            this.distances = measure(this.points);
            this.length = this.getLength();
            this.turn();

            return;
        }

        float[][] curve = this.subdivide();
        float[] lengths = new float[curve.length];
        float length = 0F;

        for (int i = 0; i < curve.length; i++)
        {
            lengths[i] = Math.max(0.001F, this.measure(curve, i));
            length += lengths[i];
        }

        this.length = length;
        this.points = new float[control.length + (int) ((control.length - 1 + (closed ? 1 : 0)) * detail)][];
        this.marks = new float[this.points.length];

        for (int i = 0; i < this.points.length; i++)
        {
            float along = (float) i / (float) (this.points.length - 1) * this.length;
            int piece = 0;

            while (piece < curve.length && along > lengths[piece] && along > 0.01F)
            {
                along -= lengths[piece];
                piece += 1;
            }

            piece = Math.min(piece, curve.length - 1);
            this.points[i] = this.sample(curve, piece + along / lengths[piece], curve.length);
            this.marks[i] = this.toMark(piece + along / lengths[piece]);
        }

        this.distances = measure(this.points);
        this.turn();
    }

    /** How far along each sample is, going from one to the next one. */
    private static float[] measure(float[][] points)
    {
        float[] distances = new float[points.length];

        for (int i = 1; i < points.length; i++)
        {
            distances[i] = distances[i - 1] + getDistance(points[i - 1], points[i]);
        }

        return distances;
    }

    /** Puts a point between each two, so the curve goes through the middles and the points only pull it. */
    private float[][] subdivide()
    {
        List<float[]> result = new ArrayList<>();
        int count = this.control.length;

        if (this.closed)
        {
            result.add(mix(this.control[0], this.control[count - 1], 0.5F));
        }

        for (int i = 0; i < count; i++)
        {
            result.add(this.control[i]);

            if (i > 0 || this.closed)
            {
                result.add(mix(this.control[i], this.control[this.closed ? (i + 1) % count : Math.min(i + 1, count - 1)], 0.5F));
            }
        }

        return result.toArray(new float[0][]);
    }

    /** From a place in the list of {@link #subdivide} to one among the points. What a closed curve has before the first point goes after the last one. */
    private float toMark(float at)
    {
        if (this.closed)
        {
            return (at - 1F) / 2F;
        }

        return at < 1F ? at : Math.min(this.control.length - 1F, (at + 1F) / 2F);
    }

    private float measure(float[][] curve, int piece)
    {
        float[] last = this.sample(curve, piece, curve.length);
        float distance = 0F;

        for (float i = 0F; i <= 1F; i += MEASURE)
        {
            float[] point = this.sample(curve, piece + i, curve.length);

            distance += getDistance(last, point);
            last = point;
        }

        return distance;
    }

    /** Gives each sample its tangent and its normal. The constructor calls it when the samples are ready. */
    protected void turn()
    {
        int last = this.points.length - 1;
        Vector3f tangent = new Vector3f(0F, 0F, 1F);
        Vector3f normal = null;

        for (int i = 0; i <= last; i++)
        {
            Vector3f direction = this.getDirection(i, tangent);

            normal = normal == null ? this.getStart(direction) : carry(normal, tangent, direction);

            if (this.upright)
            {
                normal = getUp(direction, normal);
            }

            write(this.points[i], direction, normal);
            tangent = direction;
        }

        if (this.closed && !this.upright)
        {
            this.close(last);
        }

        for (float[] point : this.points)
        {
            write(point, NORMAL, vector(point, NORMAL).rotateAxis((float) Math.toRadians(point[ANGLE]), point[TANGENT], point[TANGENT + 1], point[TANGENT + 2]));
        }
    }

    /** Where the curve goes at a sample, or the fallback when the ones next to it are in the same place. */
    private Vector3f getDirection(int index, Vector3f fallback)
    {
        int last = this.points.length - 1;
        float[] before = this.points[this.closed ? Math.floorMod(index - 1, last) : Math.max(0, index - 1)];
        float[] after = this.points[this.closed ? (index + 1) % last : Math.min(last, index + 1)];
        Vector3f direction = vector(after, 0).sub(vector(before, 0));

        return direction.lengthSquared() < 1E-12F ? new Vector3f(fallback) : direction.normalize();
    }

    /** What is up at the start. A curve that starts straight up has there the side that is up later, or it would turn at once where it leans. */
    private Vector3f getStart(Vector3f direction)
    {
        for (int i = 0; i < this.points.length; i++)
        {
            Vector3f next = this.getDirection(i, direction);
            Vector3f up = getUp(next, UNKNOWN);

            if (up != UNKNOWN)
            {
                return carry(up, next, direction);
            }
        }

        return getUp(direction, null);
    }

    /** After going around, the side that is up may not be the one it started with: the difference is spread along the whole curve. */
    private void close(int last)
    {
        Vector3f axis = vector(this.points[last], TANGENT);
        Vector3f end = vector(this.points[last], NORMAL);
        Vector3f start = vector(this.points[0], NORMAL);
        float angle = end.angleSigned(start, axis);

        for (int i = 1; i <= last; i++)
        {
            float[] point = this.points[i];

            write(point, NORMAL, vector(point, NORMAL).rotateAxis(angle * i / last, point[TANGENT], point[TANGENT + 1], point[TANGENT + 2]));
        }
    }

    /** What is up for something that goes in a direction. */
    private static Vector3f getUp(Vector3f direction, Vector3f fallback)
    {
        Vector3f up = new Vector3f(0F, 1F, 0F).fma(-direction.y, direction);

        if (up.length() >= STEEP)
        {
            return up.normalize();
        }

        /* Straight up, its back is what was up */
        return fallback != null ? fallback : new Vector3f(0F, 0F, -Math.signum(direction.y)).fma(Math.signum(direction.y) * direction.z, direction).normalize();
    }

    /** Turns a normal with the curve as little as it can. */
    private static Vector3f carry(Vector3f normal, Vector3f from, Vector3f to)
    {
        Vector3f axis = from.cross(to, new Vector3f());
        Vector3f result = new Vector3f(normal);

        if (axis.lengthSquared() > 1E-12F)
        {
            axis.normalize();
            result.rotateAxis((float) Math.acos(Math.max(-1F, Math.min(1F, from.dot(to)))), axis.x, axis.y, axis.z);
        }

        return result.normalize();
    }

    /**
     * Where something that is so far along goes: on the curve, with its front to where it goes.
     *
     * @param progress from 0 to 1 of its length; on a closed curve more than 1 goes around again
     */
    public Matrix4f getMatrix(float progress)
    {
        return this.getMatrix(progress, true);
    }

    /** How big the points make what is so far along. */
    public float getSize(float progress)
    {
        return this.at(progress)[SCALE];
    }

    /** How much the points turn around the curve what is so far along, in degrees. */
    public float getRoll(float progress)
    {
        return this.at(progress)[ANGLE];
    }

    /** @param sized whether it is as big as the points make it */
    public Matrix4f getMatrix(float progress, boolean sized)
    {
        float[] point = this.at(progress);
        Vector3f front = normalize(vector(point, TANGENT));
        Vector3f side = normalize(vector(point, NORMAL).cross(front));
        Vector3f up = front.cross(side, new Vector3f());
        float scale = sized ? point[SCALE] : 1F;

        return new Matrix4f(
            side.x * scale, side.y * scale, side.z * scale, 0F,
            up.x * scale, up.y * scale, up.z * scale, 0F,
            front.x * scale, front.y * scale, front.z * scale, 0F,
            point[0], point[1], point[2], 1F
        );
    }

    /** How a point of the path is turned and how big it is: as what goes along is when it passes closest to it. */
    public Matrix4f getTurn(PathPoint point)
    {
        return this.getMatrix(this.getClosest(point.getPlace())).setTranslation(0F, 0F, 0F).normalize3x3().scale(point.getSize());
    }

    /** How far along the curve is the closest place to a point, from 0 to 1. */
    public float getClosest(Vector3f place)
    {
        int closest = 0;
        float best = Float.MAX_VALUE;

        for (int i = 0; i < this.points.length; i++)
        {
            float distance = place.distanceSquared(this.points[i][0], this.points[i][1], this.points[i][2]);

            if (distance < best)
            {
                best = distance;
                closest = i;
            }
        }

        return this.getLength() == 0F ? 0F : this.distances[closest] / this.getLength();
    }

    /** How far along the curve a place between two samples is, from 0 to 1. */
    protected float getProgressAt(float sample)
    {
        float at = Math.max(0F, Math.min(this.points.length - 1F, sample));
        int index = Math.min(this.points.length - 2, (int) at);
        float distance = this.distances[index] + (this.distances[index + 1] - this.distances[index]) * (at - index);

        return this.getLength() == 0F ? 0F : distance / this.getLength();
    }

    public boolean isClosed()
    {
        return this.closed;
    }

    /** Of the whole curve, in blocks. */
    public float getLength()
    {
        return this.distances[this.distances.length - 1];
    }

    public int getSize()
    {
        return this.points.length;
    }

    public Vector3f getPoint(int index)
    {
        return vector(this.points[index], 0);
    }

    /** How far along the curve a sample is, in blocks. */
    float getDistance(int index)
    {
        return this.distances[index];
    }

    /** Where among the points a sample is: 1.5 is halfway from the second one to the third one, and on a closed curve -0.5 from the last one to the first one. */
    public float getMark(int index)
    {
        return this.marks[index];
    }

    float getScale(int index)
    {
        return this.points[index][SCALE];
    }

    Vector3f getTangent(int index)
    {
        return normalize(vector(this.points[index], TANGENT));
    }

    /** A direction in the plane that the curve goes through at a sample. */
    Vector3f getAcross(int index, float side, float up)
    {
        Vector3f front = this.getTangent(index);
        Vector3f left = normalize(vector(this.points[index], NORMAL).cross(front));

        return front.cross(left, new Vector3f()).mul(up).fma(side, left);
    }

    private float[] at(float progress)
    {
        float distance = (this.closed ? progress - (float) Math.floor(progress) : Math.max(0F, Math.min(1F, progress))) * this.getLength();
        int found = Arrays.binarySearch(this.distances, distance);
        int index = Math.max(0, Math.min(this.points.length - 2, found >= 0 ? found : -found - 2));
        float piece = this.distances[index + 1] - this.distances[index];

        return mix(this.points[index], this.points[index + 1], piece == 0F ? 0F : Math.min(1F, (distance - this.distances[index]) / piece));
    }

    /**
     * The point at a place of a list, where each two pieces are one curve.
     *
     * @param amount how many points there are until the first one again
     */
    protected final float[] sample(float[][] points, float at, int amount)
    {
        int last = points.length - 1;

        if (!this.closed && (at <= 0F || at >= amount - 1F))
        {
            float[] result = points[at <= 0F ? 0 : last].clone();
            Vector3f direction = at <= 0F ? normalize(vector(points[0], 0).sub(vector(points[1], 0))) : vector(points[last - 1], TANGENT);
            Vector3f place = vector(result, 0).fma(at <= 0F ? -at : at - last, direction);

            write(result, 0, place);

            return result;
        }

        int start = (int) Math.floor(at / 2F) * 2;
        int a = this.index(start, amount);
        int b = this.index(start + 1, amount);
        int c = this.index(start + 2, amount);
        /* With all the points of a list, the curve goes from where the pieces are after going around */
        float progress = amount == points.length ? getProgress(at, a, c) : getProgress(at, start, start + 2F);

        if (this.kind == PathCurveKind.ATTRACTED)
        {
            return mix(mix(points[a], points[b], progress), mix(points[b], points[c], progress), progress);
        }

        return progress < 0.5F ? mix(points[a], points[b], progress * 2F) : mix(points[b], points[c], (progress - 0.5F) * 2F);
    }

    private int index(int at, int amount)
    {
        return this.closed ? Math.floorMod(at, amount) : Math.max(0, Math.min(amount - 1, at));
    }

    private static float getProgress(float value, float from, float to)
    {
        return from == to ? (value < from ? 1F : 0F) : Math.max(0F, Math.min(1F, (value - from) / (to - from)));
    }

    private static float[] mix(float[] a, float[] b, float amount)
    {
        float[] result = new float[SIZE];

        for (int i = 0; i < SIZE; i++)
        {
            result[i] = a[i] + (b[i] - a[i]) * amount;
        }

        return result;
    }

    private static float getDistance(float[] a, float[] b)
    {
        float x = a[0] - b[0];
        float y = a[1] - b[1];
        float z = a[2] - b[2];

        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    protected static Vector3f normalize(Vector3f vector)
    {
        return vector.lengthSquared() == 0F ? vector : vector.normalize();
    }

    protected static Vector3f vector(float[] point, int index)
    {
        return new Vector3f(point[index], point[index + 1], point[index + 2]);
    }

    protected static void write(float[] point, Vector3f tangent, Vector3f normal)
    {
        write(point, TANGENT, tangent);
        write(point, NORMAL, normal);
    }

    private static void write(float[] point, int index, Vector3f vector)
    {
        point[index] = vector.x;
        point[index + 1] = vector.y;
        point[index + 2] = vector.z;
    }
}
