package mchorse.bbs_mod.film.converter.domain.mineimator;

import org.joml.Matrix4d;
import org.joml.Vector3d;

import java.util.function.IntUnaryOperator;

/** The transforms of Mine-imator, in the axes of a project: X, depth and height. */
final class MineimatorMath
{
    private MineimatorMath()
    {}

    /** A place, a turn in degrees (pitch, roll, yaw) and a scale, which goes after the turn: along the axes of the parent. */
    static Matrix4d build(Vector3d position, Vector3d rotation, Vector3d scale)
    {
        return rotate(new Matrix4d().translation(position).scale(scale), rotation);
    }

    static Matrix4d rotate(Matrix4d matrix, Vector3d degrees)
    {
        return matrix.rotateZ(Math.toRadians(-degrees.z)).rotateX(Math.toRadians(-degrees.x)).rotateY(Math.toRadians(-degrees.y));
    }

    /** The turn of a matrix without scale in degrees, the one of its two solutions that turns less. */
    static Vector3d getRotation(Matrix4d matrix)
    {
        Vector3d first = getRotation(matrix, 1D);
        Vector3d second = getRotation(matrix, -1D);

        return size(second) < size(first) ? second : first;
    }

    private static Vector3d getRotation(Matrix4d matrix, double side)
    {
        /* The first angles of a skewed matrix are not what the closest turn has, which is what Mine-imator takes */
        return extract(rotate(new Matrix4d(), extract(matrix, side)), side);
    }

    private static Vector3d extract(Matrix4d matrix, double side)
    {
        double pitch = Math.atan2(side * matrix.m21(), side * matrix.m22());
        double roll = Math.atan2(-matrix.m20(), side * Math.hypot(matrix.m00(), matrix.m10()));
        double sine = Math.sin(pitch);
        double cosine = Math.cos(pitch);
        double yaw = Math.atan2(sine * matrix.m02() - cosine * matrix.m01(), cosine * matrix.m11() - sine * matrix.m12());

        return new Vector3d(Math.toDegrees(roll), Math.toDegrees(pitch), Math.toDegrees(yaw));
    }

    private static double size(Vector3d angles)
    {
        return Math.abs(angles.x) + Math.abs(angles.y) + Math.abs(angles.z);
    }

    /** The same angle between -180 and 180. */
    static double wrap(double degrees)
    {
        return degrees - 360D * Math.round(degrees / 360D);
    }

    /** Leaves the scale of a matrix, whose axes become the ones of the world. */
    static Matrix4d removeRotation(Matrix4d matrix)
    {
        Vector3d scale = matrix.getScale(new Vector3d());

        return new Matrix4d().translation(matrix.getTranslation(new Vector3d())).scale(scale);
    }

    static Matrix4d removeScale(Matrix4d matrix)
    {
        Matrix4d result = new Matrix4d(matrix);
        Vector3d scale = matrix.getScale(new Vector3d());

        /* A column of zeros has no direction to keep */
        return scale.x == 0D || scale.y == 0D || scale.z == 0D ? result : result.scale(1D / scale.x, 1D / scale.y, 1D / scale.z);
    }

    static Matrix4d removePosition(Matrix4d matrix)
    {
        return new Matrix4d(matrix).setTranslation(0D, 0D, 0D);
    }

    static int multiply(int a, int b)
    {
        return channels((shift) -> channel(a, shift) * channel(b, shift) / 255);
    }

    static int add(int a, int b)
    {
        return channels((shift) -> Math.min(255, channel(a, shift) + channel(b, shift)));
    }

    static int mix(int a, int b, double amount)
    {
        return channels((shift) -> (int) Math.round(channel(a, shift) + (channel(b, shift) - channel(a, shift)) * amount));
    }

    static int channel(int color, int shift)
    {
        return color >> shift & 0xFF;
    }

    private static int channels(IntUnaryOperator channel)
    {
        return channel.applyAsInt(16) << 16 | channel.applyAsInt(8) << 8 | channel.applyAsInt(0);
    }
}
