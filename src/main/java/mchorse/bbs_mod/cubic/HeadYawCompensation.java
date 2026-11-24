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
     * Corrects the head for what a copy has more than its baked pose had: the yaw by {@code bodyYaw - headYaw} (the head turns by
     * {@code headYaw - bodyYaw} against the body) and the pitch by its own, with the sign {@code VanillaPlayerAnimator} gives it.
     *
     * @param flipped whether the rig faces the other way ({@code IModel#isFacingFlipped}), which flips the sign of the pitch
     */
    public static void apply(RigBone head, boolean flipped, EntityAngleOffsets delta)
    {
        if (head == null || delta == null || delta.isNone())
        {
            return;
        }

        apply(head, delta.bodyYaw() - delta.headYaw());
        applyPitch(head, flipped ? delta.pitch() : -delta.pitch());
    }

    /** Turns the head about its own X by {@code degrees}, as the pitch of the animator does (the innermost turn of Z, Y, X). */
    private static void applyPitch(RigBone head, float degrees)
    {
        if (degrees == 0F)
        {
            return;
        }

        Quaternionf orient = head.getOrient();
        Transform transform = head.getBoneTransform();

        if (orient != null)
        {
            head.setOrient(new Quaternionf(orient).mul(new Quaternionf().rotationX((float) Math.toRadians(degrees))));
        }
        else if (transform.isModeQuaternion())
        {
            transform.quat.set(new Quaternionf(transform.quat).mul(new Quaternionf().rotationX((float) Math.toRadians(degrees))));
        }
        else
        {
            transform.rotate.x += degrees * head.fromDegrees();
        }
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
