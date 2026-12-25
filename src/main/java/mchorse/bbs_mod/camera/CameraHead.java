package mchorse.bbs_mod.camera;

import mchorse.bbs_mod.camera.data.Angle;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Turns a camera as the head of a tripod: sideways around the axis the tripod stands on, and up and down until it
 * looks along that axis. The tripod of a tilted camera is tilted with it, so the picture always moves in the direction
 * of the turn and in a straight line. Keeping the roll instead would make it go in circles around the vertical.
 */
public final class CameraHead
{
    /** The roll, in radians, under which a camera counts as level. */
    private static final float LEVEL = 0.0002F;
    /** How far the rotation can be from the one it was left at, as it can be kept in degrees in between. */
    private static final float SAME = 0.0001F;

    /** From the tripod to the world. */
    private final Quaternionf tripod = new Quaternionf();
    /** Pitch and yaw over the tripod. */
    private float pitch;
    private float yaw;
    /** How the last turn left a tilted camera, which goes on with the same tripod. */
    private final Vector3f left = new Vector3f(Float.NaN);

    /**
     * @param rotation pitch, yaw and roll in radians
     * @param right radians to turn towards the right side of the screen
     * @param down radians to turn towards the bottom of the screen
     * @param limit how much it can look up or down
     */
    public void turn(Vector3f rotation, float right, float down, float limit)
    {
        boolean same = this.left.isFinite() && this.left.distanceSquared(rotation) < SAME * SAME;

        if (!same && Math.abs(Math.sin(rotation.z / 2F)) < LEVEL / 2F)
        {
            rotation.x = tilt(rotation.x, down, limit);
            rotation.y += right;

            return;
        }

        if (!same)
        {
            this.pitch = rotation.x;
            this.yaw = rotation.y;
            this.tripod.set(CameraOrientation.rotation(toAngle(rotation.x, rotation.y, rotation.z)))
                .mul(CameraOrientation.rotation(toAngle(this.pitch, this.yaw, 0F)).conjugate());
        }

        this.pitch = tilt(this.pitch, down, limit);
        this.yaw += right;

        Angle angle = toAngle(rotation.x, rotation.y, rotation.z);

        CameraOrientation.follow(angle, new Quaternionf(this.tripod).mul(CameraOrientation.rotation(toAngle(this.pitch, this.yaw, 0F))));
        rotation.set(MathUtils.toRad(angle.pitch), MathUtils.toRad(angle.yaw), MathUtils.toRad(angle.roll));
        this.left.set(rotation);
    }

    /** One that was already over the limit doesn't jump, but it doesn't go farther. */
    private static float tilt(float pitch, float down, float limit)
    {
        float reach = Math.max(limit, Math.abs(pitch));

        return MathUtils.clamp(pitch + down, -reach, reach);
    }

    private static Angle toAngle(float pitch, float yaw, float roll)
    {
        return new Angle(MathUtils.toDeg(yaw), MathUtils.toDeg(pitch), MathUtils.toDeg(roll), 0F);
    }
}
