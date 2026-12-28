package mchorse.bbs_mod.film.converter.domain.mineimator;

import org.joml.Matrix4d;
import org.joml.Vector3d;
import org.joml.Vector3f;

import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The curve of a path: points at the same distance from each other, each one with where the curve goes and which side is up.
 * Mine-imator measures it in single precision, and where a closed path ends depends on how those numbers are rounded.
 */
final class MineimatorPath
{
    private static final int ANGLE = 3;
    private static final int SCALE = 4;
    private static final int TANGENT = 5;
    private static final int NORMAL = 8;
    /** The place, the angle, the scale, the tangent and the normal of a point. */
    private static final int SIZE = 11;
    private static final float MEASURE = 0.05F;

    private final float[][] control;
    private final boolean closed;
    private final boolean smooth;
    private final float[][] points;
    private float length;

    /** A point from its place, its turn around the curve and its scale. */
    static float[] createPoint(Vector3d position, double angle, double scale)
    {
        float[] point = new float[SIZE];

        point[0] = (float) position.x;
        point[1] = (float) position.y;
        point[2] = (float) position.z;
        point[ANGLE] = (float) angle;
        point[SCALE] = (float) scale;

        return point;
    }

    /** The curve of a path object, the last one if its points did not move, or {@code null} with less than two points. */
    static MineimatorPath create(JsonObject data, float[][] control, MineimatorPath last)
    {
        if (control.length < 2)
        {
            return null;
        }

        if (last != null && Arrays.deepEquals(control, last.control))
        {
            return last;
        }

        JsonObject settings = MineimatorProjectReader.object(data, "path");

        return new MineimatorPath(
            control, MineimatorProjectReader.flag(settings, "closed", false), MineimatorProjectReader.flag(settings, "smooth", true),
            MineimatorProjectReader.number(settings, "detail", 6D)
        );
    }

    private MineimatorPath(float[][] control, boolean closed, boolean smooth, double detail)
    {
        this.control = control;
        this.closed = closed;
        this.smooth = smooth;

        float[][] curve = this.subdivide();
        float[] lengths = new float[curve.length];

        for (int i = 0; i < curve.length; i++)
        {
            lengths[i] = Math.max(0.001F, this.measure(curve, i));
            this.length += lengths[i];
        }

        this.points = new float[control.length + (int) ((control.length - 1 + (closed ? 1 : 0)) * detail)][];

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
        }

        this.turn();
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

    /** Gives each point its tangent and a normal that turns with the curve as little as it can. */
    private void turn()
    {
        int count = this.points.length;
        float[] last = this.sample(this.points, 0F, count);
        float[] next = this.sample(this.points, 1F, count);
        Vector3f tangent = getDirection(vector(last, 0), vector(next, 0));
        Vector3f normal = Math.abs(tangent.z) == 1F ? new Vector3f(tangent.z, 0F, 0F) : getNormal(tangent);

        write(this.points[0], tangent, normal);

        for (int i = 1; i < count; i++)
        {
            last = next;
            next = this.sample(this.points, i + 1F, count);

            Vector3f direction = getDirection(vector(last, 0), vector(next, 0));
            Vector3f axis = tangent.cross(direction, new Vector3f());
            float angle = (float) Math.acos(Math.max(-1F, Math.min(1F, tangent.dot(direction))));

            if (axis.lengthSquared() > 0F)
            {
                axis.normalize();
                normal.rotateAxis(angle, axis.x, axis.y, axis.z).normalize();
            }

            write(this.points[i], direction, new Vector3f(normal).rotateAxis((float) Math.toRadians(next[ANGLE]), direction.x, direction.y, direction.z));
            tangent = direction;
        }

        if (this.closed && count >= 3)
        {
            float[] first = this.points[0];
            float[] before = this.points[count - 3];

            write(this.points[count - 2], normalize(vector(before, TANGENT).add(vector(first, TANGENT))), normalize(vector(before, NORMAL).add(vector(first, NORMAL))));
            write(this.points[count - 1], vector(first, TANGENT), vector(first, NORMAL));
        }
    }

    /** Where something that is so far along the path goes: at the point, looking along the curve. */
    Matrix4d getMatrix(double offset)
    {
        float[] point = this.at(offset);
        /* Out of an open path it keeps the direction, but it does not go further than its end */
        float[] place = this.closed ? point : this.at(Math.max(0D, Math.min(this.length, offset)));
        Vector3f tangent = normalize(vector(point, TANGENT));
        Vector3f normal = normalize(vector(point, NORMAL));
        Vector3f side = normalize(tangent.cross(normal, new Vector3f()));

        return new Matrix4d(
            side.x, side.y, side.z, 0D,
            tangent.x, tangent.y, tangent.z, 0D,
            normal.x, normal.y, normal.z, 0D,
            place[0], place[1], place[2], 1D
        );
    }

    boolean isClosed()
    {
        return this.closed;
    }

    int getSize()
    {
        return this.points.length;
    }

    Vector3d getPlace(int point)
    {
        return new Vector3d(vector(this.points[point], 0));
    }

    double getScale(int point)
    {
        return this.points[point][SCALE];
    }

    Vector3d getTangent(int point)
    {
        return new Vector3d(vector(this.points[point], TANGENT));
    }

    Vector3d getNormal(int point)
    {
        return new Vector3d(vector(this.points[point], NORMAL));
    }

    Vector3d getSide(int point)
    {
        return this.getTangent(point).cross(this.getNormal(point)).normalize();
    }

    private float[] at(double offset)
    {
        int last = this.points.length - 1;

        return this.sample(this.points, (float) (offset / this.length * last), this.closed ? last : last + 1);
    }

    /**
     * The point at a place of a list, where each two pieces are one curve.
     *
     * @param amount how many points there are until the first one again
     */
    private float[] sample(float[][] points, float at, int amount)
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

        if (this.smooth)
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

    /** The sum goes in the order of Mine-imator, so it is rounded the same. */
    private static float getDistance(float[] a, float[] b)
    {
        float x = a[0] - b[0];
        float y = a[1] - b[1];
        float z = a[2] - b[2];

        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    private static Vector3f getDirection(Vector3f from, Vector3f to)
    {
        Vector3f direction = to.sub(from);

        return direction.lengthSquared() == 0F ? direction.set(0F, 1F, 0F) : direction.normalize();
    }

    /** The one that is closest to up. */
    private static Vector3f getNormal(Vector3f tangent)
    {
        return normalize(new Vector3f(-tangent.x * tangent.z, -tangent.y * tangent.z, tangent.x * tangent.x + tangent.y * tangent.y));
    }

    private static Vector3f normalize(Vector3f vector)
    {
        return vector.lengthSquared() == 0F ? vector : vector.normalize();
    }

    private static Vector3f vector(float[] point, int index)
    {
        return new Vector3f(point[index], point[index + 1], point[index + 2]);
    }

    private static void write(float[] point, Vector3f tangent, Vector3f normal)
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
