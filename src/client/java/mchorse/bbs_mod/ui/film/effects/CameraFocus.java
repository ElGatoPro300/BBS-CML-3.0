package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.camera.clips.effects.EffectsParameters;

import org.joml.Vector3f;

import java.util.Map;

/** Reads what the focus of the camera is set to. */
public final class CameraFocus
{
    private CameraFocus()
    {}

    public static boolean isActive(Map<String, Double> values)
    {
        return values != null && values.getOrDefault(EffectsClip.FOCUS_STRENGTH, 0D) > 0.0001D;
    }

    public static double get(Map<String, Double> values, String id)
    {
        return values.getOrDefault(id, EffectsParameters.neutral(id));
    }

    public static boolean hasTarget(Map<String, Double> values)
    {
        return values.containsKey(EffectsClip.FOCUS_TARGET_X);
    }

    /** How much of the distance is taken from the middle of the picture. An actor that is followed always wins. */
    public static double getAutofocus(Map<String, Double> values)
    {
        return hasTarget(values) ? 0D : get(values, EffectsClip.FOCUS_AUTOFOCUS);
    }

    /** Blocks along the look of the camera to what is in focus. */
    public static double getDistance(Map<String, Double> values, double x, double y, double z, Vector3f look)
    {
        double distance = get(values, EffectsClip.FOCUS_DISTANCE);

        if (hasTarget(values))
        {
            distance = (values.get(EffectsClip.FOCUS_TARGET_X) - x) * look.x
                + (values.get(EffectsClip.FOCUS_TARGET_Y) - y) * look.y
                + (values.get(EffectsClip.FOCUS_TARGET_Z) - z) * look.z;
        }

        return Math.max(distance, EffectsParameters.min(EffectsClip.FOCUS_DISTANCE));
    }
}
