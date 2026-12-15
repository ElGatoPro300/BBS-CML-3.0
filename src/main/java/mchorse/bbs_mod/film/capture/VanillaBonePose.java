package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import java.util.Map;

/**
 * The maths of the vanilla mob playback: turns the angles a vanilla model gave to a bone into a
 * pose transform that puts the bone there again, and decides which bones are worth a keyframe.
 * A bone in a pose with {@code fix} 1 ignores the animation of the game and takes the pose, so
 * only the bones that really moved are written and the rest keep following the game.
 */
public final class VanillaBonePose
{
    public static final float ROTATION_THRESHOLD = 0.05F;
    public static final float TRANSLATE_THRESHOLD = 0.05F;
    public static final float SCALE_THRESHOLD = 0.01F;
    /** Anything under this is the bone standing at rest, whatever the moment. */
    public static final float REST = 0.001F;
    public static final float EQUAL_EPSILON = 0.001F;

    private VanillaBonePose()
    {}

    /**
     * The transform that puts a bone where the model left it. The game turns a mob model upside
     * down, so the pose adds its rotation around X and Y with the sign changed (see the pose
     * render context of the mob form): the pitch and the yaw are taken from the rest, the roll to it.
     */
    public static PoseTransform fromAngles(
        float restPitch, float restYaw, float restRoll, float restX, float restY, float restZ,
        float pitch, float yaw, float roll, float x, float y, float z, float scaleX, float scaleY, float scaleZ)
    {
        PoseTransform transform = new PoseTransform();

        transform.rotate.set(restPitch - pitch, restYaw - yaw, roll - restRoll);
        transform.translate.set(x - restX, y - restY, z - restZ);
        transform.scale.set(scaleX, scaleY, scaleZ);

        return transform;
    }

    /** Whether the bone moved from its rest at all. */
    public static boolean moved(PoseTransform transform)
    {
        return maxRotation(transform) > REST || maxTranslation(transform) > REST || maxScale(transform) > REST;
    }

    /** Whether the bone moved enough to be taken over: always when the mob uses an item, is hurt or dies. */
    public static boolean worthKeeping(PoseTransform transform, boolean forced)
    {
        if (!moved(transform))
        {
            return false;
        }

        return forced || maxRotation(transform) >= ROTATION_THRESHOLD || maxTranslation(transform) >= TRANSLATE_THRESHOLD || maxScale(transform) >= SCALE_THRESHOLD;
    }

    public static boolean approximatelyEqual(Pose a, Pose b)
    {
        if (a == b)
        {
            return true;
        }

        if (a == null || b == null || a.transforms.size() != b.transforms.size())
        {
            return false;
        }

        for (Map.Entry<String, PoseTransform> entry : a.transforms.entrySet())
        {
            PoseTransform other = b.transforms.get(entry.getKey());

            if (other == null || !approximatelyEqual(entry.getValue(), other))
            {
                return false;
            }
        }

        return true;
    }

    private static boolean approximatelyEqual(PoseTransform a, PoseTransform b)
    {
        return Math.abs(a.fix - b.fix) <= EQUAL_EPSILON
            && Math.abs(a.rotate.x - b.rotate.x) <= EQUAL_EPSILON
            && Math.abs(a.rotate.y - b.rotate.y) <= EQUAL_EPSILON
            && Math.abs(a.rotate.z - b.rotate.z) <= EQUAL_EPSILON
            && Math.abs(a.translate.x - b.translate.x) <= EQUAL_EPSILON
            && Math.abs(a.translate.y - b.translate.y) <= EQUAL_EPSILON
            && Math.abs(a.translate.z - b.translate.z) <= EQUAL_EPSILON
            && Math.abs(a.scale.x - b.scale.x) <= EQUAL_EPSILON
            && Math.abs(a.scale.y - b.scale.y) <= EQUAL_EPSILON
            && Math.abs(a.scale.z - b.scale.z) <= EQUAL_EPSILON;
    }

    private static float maxRotation(PoseTransform transform)
    {
        return Math.max(Math.abs(transform.rotate.x), Math.max(Math.abs(transform.rotate.y), Math.abs(transform.rotate.z)));
    }

    private static float maxTranslation(PoseTransform transform)
    {
        return Math.max(Math.abs(transform.translate.x), Math.max(Math.abs(transform.translate.y), Math.abs(transform.translate.z)));
    }

    private static float maxScale(PoseTransform transform)
    {
        return Math.max(Math.abs(transform.scale.x - 1F), Math.max(Math.abs(transform.scale.y - 1F), Math.abs(transform.scale.z - 1F)));
    }
}
