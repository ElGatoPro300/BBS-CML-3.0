package mchorse.bbs_mod.camera;

import mchorse.bbs_mod.camera.data.Angle;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Conversions of the angles of the camera that keep them continuous with the ones they come from. */
public final class CameraOrientation
{
    /** Over this the camera looks straight up or down, and the yaw and the roll turn it the same way. */
    private static final float POLE = 0.99999F;
    /** The roll, in degrees, under which a camera counts as level. */
    private static final float LEVEL = 0.01F;

    private CameraOrientation()
    {}

    /** The rotation of the camera in the world: it looks at its -Z, and X and Y are its right and its top. */
    public static Quaternionf rotation(Angle angle)
    {
        return new Quaternionf()
            .rotateY(MathUtils.toRad(-angle.yaw))
            .rotateX(MathUtils.toRad(-angle.pitch))
            .rotateZ(MathUtils.toRad(-angle.roll));
    }

    /**
     * Sets the angles to the ones of a rotation. Two sets of angles give the same rotation, the one that
     * is closer to the angles as they were is used, so a turn over the top doesn't flip them.
     */
    public static void follow(Angle angle, Quaternionf rotation)
    {
        Matrix3f matrix = new Matrix3f().rotation(rotation);
        float sin = MathUtils.clamp(-matrix.m21, -1F, 1F);

        if (Math.abs(sin) > POLE)
        {
            /* The roll stays, so the whole turn goes to the yaw */
            matrix.rotateZ(MathUtils.toRad(angle.roll));
            follow(angle, MathUtils.toDeg((float) Math.atan2(matrix.m02, matrix.m00)), -90F * Math.signum(sin), angle.roll);

            return;
        }

        float yaw = MathUtils.toDeg((float) -Math.atan2(matrix.m20, matrix.m22));
        float pitch = MathUtils.toDeg((float) -Math.asin(sin));
        float roll = MathUtils.toDeg((float) -Math.atan2(matrix.m01, matrix.m11));

        if (distance(angle, yaw + 180F, 180F - pitch, roll + 180F) < distance(angle, yaw, pitch, roll))
        {
            follow(angle, yaw + 180F, 180F - pitch, roll + 180F);
        }
        else
        {
            follow(angle, yaw, pitch, roll);
        }
    }

    /**
     * Sets the angles to the ones of a camera turned around its own top axis. A level camera turns around the
     * vertical of the world instead, as a camera on a tripod does, so it stays level.
     */
    public static void pan(Angle angle, Angle start, Quaternionf turn)
    {
        if (Math.abs(closest(0F, start.roll)) >= LEVEL)
        {
            follow(angle, new Quaternionf(turn).mul(rotation(start)));

            return;
        }

        Vector3f top = rotation(start).transform(new Vector3f(0F, 1F, 0F));
        float degrees = MathUtils.toDeg(2F * (float) Math.atan2(top.dot(turn.x, turn.y, turn.z), turn.w));

        follow(angle, start.yaw - degrees, start.pitch, start.roll);
    }

    private static float distance(Angle angle, float yaw, float pitch, float roll)
    {
        return Math.abs(closest(angle.yaw, yaw) - angle.yaw)
            + Math.abs(closest(angle.pitch, pitch) - angle.pitch)
            + Math.abs(closest(angle.roll, roll) - angle.roll);
    }

    /** Sets the angles without going around: each one takes the turn that is closest to the one it had. */
    public static void follow(Angle angle, float yaw, float pitch, float roll)
    {
        angle.set(closest(angle.yaw, yaw), closest(angle.pitch, pitch), closest(angle.roll, roll), angle.fov);
    }

    /** The same direction as {@code next}, on the turn that is closest to {@code previous}. */
    public static float closest(float previous, float next)
    {
        return next - 360F * Math.round((next - previous) / 360F);
    }
}
