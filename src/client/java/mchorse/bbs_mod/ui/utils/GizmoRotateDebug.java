package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.utils.pose.Transform;

import com.mojang.logging.LogUtils;

import org.slf4j.Logger;

/**
 * Temporary trace of the rotation the keyframe editors receive from a gizmo drag, for hunting a rotation that keeps
 * growing while the mouse rests. It logs the target of every update, the rotation shown before and after it and how
 * many values the update edited. Capped, so it cannot flood the log.
 */
public final class GizmoRotateDebug
{
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MAX_LINES = 600;
    private static int lines;

    private GizmoRotateDebug()
    {}

    /** @return the rotation of a transform in degrees, to compare before and after an update */
    public static float[] rotation(Transform transform)
    {
        if (transform == null)
        {
            return null;
        }

        return new float[] {
            (float) Math.toDegrees(transform.rotate.x),
            (float) Math.toDegrees(transform.rotate.y),
            (float) Math.toDegrees(transform.rotate.z)
        };
    }

    public static void log(String where, double x, double y, double z, float[] before, Transform after, int edits)
    {
        if (lines >= MAX_LINES)
        {
            return;
        }

        lines += 1;

        float[] now = rotation(after);

        LOGGER.info("[gizmo rotate] {} target=({}, {}, {}) before={} after={} edits={}{}", where,
            round(x), round(y), round(z), format(before), format(now), edits, lines == MAX_LINES ? " (cap reached)" : "");
    }

    private static String format(float[] value)
    {
        return value == null ? "null" : "(" + round(value[0]) + ", " + round(value[1]) + ", " + round(value[2]) + ")";
    }

    private static double round(double value)
    {
        return Math.round(value * 100D) / 100D;
    }
}
