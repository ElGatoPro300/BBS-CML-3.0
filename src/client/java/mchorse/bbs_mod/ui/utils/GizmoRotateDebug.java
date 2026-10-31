package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix3f;
import org.joml.Vector3f;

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

    /** Logs a basis by columns with its determinant: a negative one is a mirrored frame. */
    public static void basis(String label, Matrix3f basis)
    {
        if (lines >= MAX_LINES)
        {
            return;
        }

        lines += 1;

        Vector3f x = basis.getColumn(0, new Vector3f());
        Vector3f y = basis.getColumn(1, new Vector3f());
        Vector3f z = basis.getColumn(2, new Vector3f());

        LOGGER.info("[gizmo axes] {} x={} y={} z={} det={}", label, vector(x), vector(y), vector(z), round(basis.determinant()));
    }

    public static void note(String message, Object... arguments)
    {
        if (lines >= MAX_LINES)
        {
            return;
        }

        lines += 1;
        LOGGER.info("[gizmo drag] " + message, arguments);
    }

    private static String vector(Vector3f v)
    {
        return "(" + round(v.x) + ", " + round(v.y) + ", " + round(v.z) + ")";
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
