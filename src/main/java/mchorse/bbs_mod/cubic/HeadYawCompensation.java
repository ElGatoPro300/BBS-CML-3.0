package mchorse.bbs_mod.cubic;

import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Quaternionf;

/**
 * Turns the head bone of a baked pose by the difference between the body yaw offset a copy has now and the one the original had when
 * the pose was baked. A model whose head turns by {@code headYaw - bodyYaw} (the vanilla player animator) holds that difference in
 * the head, so without this a copy that has another body offset than the original had moves its head with its body. Zero-UI.
 */
public final class HeadYawCompensation
{
    private HeadYawCompensation()
    {
    }

    /**
     * @param head    the head bone (may be {@code null}: nothing happens)
     * @param degrees how much more body yaw the copy has than the baked pose had; the head turns by the same angle
     *                (its yaw is {@code -(headYaw - bodyYaw)}, so a larger body yaw adds to its {@code rotate.y})
     */
    public static void apply(RigBone head, float degrees)
    {
        if (head == null || degrees == 0F)
        {
            return;
        }

        float turn = degrees * head.fromDegrees();
        Quaternionf orient = head.getOrient();
        Transform transform = head.getBoneTransform();

        if (orient != null)
        {
            /* An orientation (IK) replaces the Euler angles: the yaw is the outermost turn of the head */
            head.setOrient(new Quaternionf().rotationY((float) Math.toRadians(degrees)).mul(orient));
        }
        else if (transform.isModeQuaternion())
        {
            transform.quat.set(new Quaternionf().rotationY((float) Math.toRadians(degrees)).mul(transform.quat));
        }
        else
        {
            transform.rotate.y += turn;
        }
    }
}
