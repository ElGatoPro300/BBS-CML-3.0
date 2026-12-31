package mchorse.bbs_mod.film.converter.domain.mineimator;

import mchorse.bbs_mod.forms.path.PathCurve;
import mchorse.bbs_mod.forms.path.PathCurveKind;

import org.joml.Matrix4d;
import org.joml.Vector3d;
import org.joml.Vector3f;

import com.google.gson.JsonObject;

import java.util.Arrays;

/**
 * The curve of a path as Mine-imator has it: Z is up, what goes along looks along Y, and the distance is in its own units.
 * It measures in single precision, and where a closed path ends depends on how those numbers are rounded.
 */
final class MineimatorPath extends PathCurve
{
    private final float[][] control;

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
        super(control, closed, smooth ? PathCurveKind.ATTRACTED : PathCurveKind.STRAIGHT, detail, false);

        this.control = control;
    }

    /** Gives each point its tangent and a normal that turns with the curve as little as it can. */
    @Override
    protected void turn()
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

        if (this.isClosed() && count >= 3)
        {
            float[] first = this.points[0];
            float[] before = this.points[count - 3];

            write(this.points[count - 2], normalize(vector(before, TANGENT).add(vector(first, TANGENT))), normalize(vector(before, NORMAL).add(vector(first, NORMAL))));
            write(this.points[count - 1], vector(first, TANGENT), vector(first, NORMAL));
        }
    }

    /** Where something that is so far along the path goes: at the point, looking along the curve. */
    Matrix4d getPlaceMatrix(double offset)
    {
        float[] point = this.atDistance(offset);
        /* Out of an open path it keeps the direction, but it does not go further than its end */
        float[] place = this.isClosed() ? point : this.atDistance(Math.max(0D, Math.min(this.length, offset)));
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

    /** How far along the curve that place is, from 0 to 1 of its length; more than 1 after going around a closed one. */
    double getProgress(double offset)
    {
        int last = this.points.length - 1;
        double at = offset / this.length * last;
        double turns = this.isClosed() ? Math.floor(at / last) : 0D;

        return turns + this.getProgressAt((float) (at - turns * last));
    }

    /** The points it was made from. */
    float[][] getControl()
    {
        return this.control;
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

    private float[] atDistance(double offset)
    {
        int last = this.points.length - 1;

        return this.sample(this.points, (float) (offset / this.length * last), this.isClosed() ? last : last + 1);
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
}
