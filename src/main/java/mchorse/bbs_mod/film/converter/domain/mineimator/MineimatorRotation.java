package mchorse.bbs_mod.film.converter.domain.mineimator;

import org.joml.Matrix4d;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Turns of this mod, whose three angles are always enough: the ones of {@code Transform.rotate}, in radians. */
final class MineimatorRotation
{
    /** How near to 90 degrees the middle angle makes the other two the same one. */
    private static final double LOCKED = 0.9999999D;

    private MineimatorRotation()
    {}

    /**
     * @param matrix without scale
     * @param previous the angles of the frame before, or {@code null}: the result is the nearest to them, so the way between
     *                 two frames is never a whole turn
     */
    static Vector3d of(Matrix4d matrix, Vector3d previous)
    {
        Vector3d near = previous == null ? new Vector3d() : previous;
        double sine = Math.max(-1D, Math.min(1D, -matrix.m02()));

        if (Math.abs(sine) > LOCKED)
        {
            /* Only the sum or the difference of the other two is known */
            double together = Math.atan2(-matrix.m10(), matrix.m11());

            return nearest(new Vector3d(near.x, Math.asin(sine), together + Math.signum(sine) * near.x), near);
        }

        Vector3d first = nearest(new Vector3d(Math.atan2(matrix.m12(), matrix.m22()), Math.asin(sine), Math.atan2(matrix.m01(), matrix.m00())), near);
        Vector3d second = nearest(new Vector3d(first.x + Math.PI, Math.PI - first.y, first.z + Math.PI), near);

        return second.distanceSquared(near) < first.distanceSquared(near) ? second : first;
    }

    private static Vector3d nearest(Vector3d angles, Vector3d near)
    {
        for (int i = 0; i < 3; i++)
        {
            double angle = angles.get(i);

            angles.setComponent(i, angle - 2D * Math.PI * Math.round((angle - near.get(i)) / (2D * Math.PI)));
        }

        return angles;
    }

    static Quaterniond toQuaternion(double x, double y, double z)
    {
        return new Quaterniond().rotationZYX(z, y, x);
    }

    /** The angle between two turns, in radians. */
    static double getDifference(Quaterniond a, Quaterniond b)
    {
        double dot = Math.abs(a.x * b.x + a.y * b.y + a.z * b.z + a.w * b.w);

        return 2D * Math.acos(Math.min(1D, dot));
    }
}
