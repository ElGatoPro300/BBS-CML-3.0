package mchorse.bbs_mod.camera.clips.effects;

/** Shared neutral values and editing limits for scene effects. */
public final class EffectsParameters
{
    public static double neutral(String id)
    {
        return switch (id)
        {
            case EffectsClip.ABERRATION_RADIUS, EffectsClip.ABERRATION_HARDNESS,
                EffectsClip.LENS_RADIUS_X, EffectsClip.LENS_RADIUS_Y, EffectsClip.LENS_HARDNESS,
                EffectsClip.GRAIN_SIZE, EffectsClip.HEAT_SPEED, EffectsClip.EYE_WIDTH,
                EffectsClip.EYE_ZOOM, EffectsClip.LETTERBOX_ZOOM -> 1D;
            case EffectsClip.VIGNETTE_SMOOTHNESS, EffectsClip.EYE_SMOOTHNESS -> 0.5D;
            case EffectsClip.HEAT_SCALE -> 10D;
            default -> 0D;
        };
    }

    public static int neutralColor(String id)
    {
        return EffectsClip.COLOR_TINT.equals(id) ? 0xFFFFFFFF : 0xFF000000;
    }

    public static double min(String id)
    {
        if (EffectsClip.ABERRATION_HARDNESS.equals(id))
        {
            return 0D;
        }
        if (id.endsWith("zoom") || id.endsWith("hardness") || id.endsWith("radius_x") || id.endsWith("radius_y")
            || EffectsClip.ABERRATION_RADIUS.equals(id) || EffectsClip.GRAIN_SIZE.equals(id) || EffectsClip.HEAT_SCALE.equals(id))
        {
            return 0.01D;
        }
        return switch (id)
        {
            case EffectsClip.GRADE_BRIGHTNESS, EffectsClip.GRADE_CONTRAST, EffectsClip.GRADE_SATURATION,
                EffectsClip.LENS_DISTORTION, EffectsClip.ABERRATION_BALANCE -> -1D;
            case EffectsClip.GRADE_HUE, EffectsClip.ABERRATION_ANGLE, EffectsClip.LETTERBOX_ROTATION, EffectsClip.EYE_ROTATION -> -360D;
            case EffectsClip.LETTERBOX_OFFSET_X, EffectsClip.LETTERBOX_OFFSET_Y,
                EffectsClip.EYE_OFFSET_X, EffectsClip.EYE_OFFSET_Y -> -4096D;
            default -> 0D;
        };
    }

    public static double max(String id)
    {
        if (EffectsClip.ABERRATION_HARDNESS.equals(id))
        {
            return 1D;
        }
        if (EffectsClip.EYE_WIDTH.equals(id))
        {
            return 4D;
        }
        if (id.endsWith("zoom") || id.endsWith("hardness") || id.endsWith("radius") || id.endsWith("radius_x") || id.endsWith("radius_y"))
        {
            return 10D;
        }
        return switch (id)
        {
            case EffectsClip.GRADE_HUE, EffectsClip.ABERRATION_ANGLE, EffectsClip.LETTERBOX_ROTATION, EffectsClip.EYE_ROTATION -> 360D;
            case EffectsClip.LETTERBOX_OFFSET_X, EffectsClip.LETTERBOX_OFFSET_Y,
                EffectsClip.EYE_OFFSET_X, EffectsClip.EYE_OFFSET_Y -> 4096D;
            case EffectsClip.GRAIN_SIZE, EffectsClip.HEAT_SCALE -> 100D;
            case EffectsClip.HEAT_SPEED -> 20D;
            default -> 1D;
        };
    }

    public static double finite(String id, double value)
    {
        return Double.isFinite(value) ? value : neutral(id);
    }

    private EffectsParameters()
    {}
}
