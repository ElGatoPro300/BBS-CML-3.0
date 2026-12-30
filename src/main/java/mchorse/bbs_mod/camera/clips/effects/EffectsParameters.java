package mchorse.bbs_mod.camera.clips.effects;

import mchorse.bbs_mod.camera.CameraLens;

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
                EffectsClip.EYE_ZOOM, EffectsClip.LETTERBOX_ZOOM,
                EffectsClip.GRADE_LEVELS_WHITE, EffectsClip.GRADE_LEVELS_GAMMA -> 1D;
            case EffectsClip.FOCUS_DISTANCE -> 5D;
            case EffectsClip.FOCUS_FSTOP -> 0.2D;
            case EffectsClip.FOCUS_SENSOR -> CameraLens.DEFAULT_SENSOR;
            case EffectsClip.VIGNETTE_SMOOTHNESS, EffectsClip.EYE_SMOOTHNESS,
                EffectsClip.IMPACT_THRESHOLD, EffectsClip.IMPACT_CENTER_X,
                EffectsClip.IMPACT_CENTER_Y, EffectsClip.UNDERWATER_DISTORTION,
                EffectsClip.UNDERWATER_FOG, EffectsClip.CRT_SCANLINES -> 0.5D;
            case EffectsClip.SPEEDLINES_RADIUS -> 0.45D;
            case EffectsClip.HALFTONE_CMYK_SHIFT -> 0.4D;
            case EffectsClip.CRT_CURVATURE, EffectsClip.HALFTONE_HATCHING -> 0.35D;
            case EffectsClip.UNDERWATER_CAUSTICS -> 0.6D;
            case EffectsClip.BLOOM_RADIUS -> 0.65D;
            case EffectsClip.HALFTONE_FOCUS_DISTANCE -> 0.15D;
            case EffectsClip.HALFTONE_FOCUS_RANGE -> 0.08D;
            case EffectsClip.IMPACT_CONTRAST -> 0.95D;
            case EffectsClip.IMPACT_EDGE_STRENGTH, EffectsClip.IMPACT_RAYS_STRENGTH,
                EffectsClip.BLOOM_THRESHOLD -> 0.8D;
            case EffectsClip.IMPACT_EDGE_THICKNESS -> 1.5D;
            case EffectsClip.IMPACT_BLAST_RADIUS -> 0.35D;
            case EffectsClip.IMPACT_RAYS_DENSITY -> 45D;
            case EffectsClip.IMPACT_SLASH_ANGLE -> -15D;
            case EffectsClip.IMPACT_SLASH_WIDTH -> 0.08D;
            case EffectsClip.IMPACT_DEPTH_CUTOFF -> 0.2D;
            case EffectsClip.HEAT_SCALE, EffectsClip.SPEEDLINES_SPEED -> 10D;
            case EffectsClip.PIXELATE_SIZE -> 6D;
            case EffectsClip.GLITCH_BLOCKS -> 16D;
            case EffectsClip.GLITCH_SPEED -> 8D;
            case EffectsClip.SPEEDLINES_DENSITY -> 48D;
            case EffectsClip.HALFTONE_SCALE -> 90D;
            case EffectsClip.HALFTONE_ANGLE -> 45D;
            case EffectsClip.SWIRL_ANGLE -> 180D;
            case EffectsClip.SWIRL_RADIUS, EffectsClip.CARTOON_BRIGHTNESS, EffectsClip.CARTOON_CONTRAST,
                EffectsClip.OUTLINE_NORMAL, EffectsClip.BLOOM_DIRT_SIZE -> 1D;
            case EffectsClip.CARTOON_RADIUS, EffectsClip.OUTLINE_RADIUS -> 4D;
            case EffectsClip.CARTOON_LEVELS -> 100D;
            case EffectsClip.CARTOON_EDGES, EffectsClip.OUTLINE_DEPTH -> 0.2D;
            case EffectsClip.CARTOON_DOTS -> 0.26D;
            case EffectsClip.CARTOON_DOT_SIZE -> 75D;
            case EffectsClip.CARTOON_DOT_SOFTNESS -> 0.3D;
            case EffectsClip.OUTLINE_DEPTH_FADE -> 0.5D;
            case EffectsClip.OUTLINE_NORMAL_THRESHOLD -> 0.1D;
            case EffectsClip.OUTLINE_NORMAL_FADE -> 3D;
            case EffectsClip.SORT_LOW -> 0.25D;
            case EffectsClip.SORT_HIGH -> 0.8D;
            case EffectsClip.SORT_LENGTH -> 64D;
            default -> 0D;
        };
    }

    /** Whether each whole number of a parameter is a different thing, with nothing between two of them. */
    public static boolean isChoice(String id)
    {
        return EffectsClip.OUTLINE_BLEND.equals(id) || EffectsClip.GRADE_FILM_CURVE.equals(id) || EffectsClip.SORT_DIRECTION.equals(id) || EffectsClip.SORT_MODE.equals(id);
    }

    public static int neutralColor(String id)
    {
        if (EffectsClip.IMPACT_CORE_COLOR.equals(id))
        {
            return 0xFFFFF4CC;
        }
        if (EffectsClip.UNDERWATER_COLOR.equals(id))
        {
            return 0xFF0A4D68;
        }
        if (EffectsClip.GRADIENT_COLOR_A.equals(id))
        {
            return 0xFF1A4B8C;
        }
        if (EffectsClip.GRADIENT_COLOR_B.equals(id))
        {
            return 0xFFFF8A3D;
        }
        return EffectsClip.COLOR_TINT.equals(id)
            || EffectsClip.IMPACT_LIGHT_COLOR.equals(id)
            || EffectsClip.BLOOM_DIRT_COLOR.equals(id)
            || EffectsClip.SPEEDLINES_COLOR.equals(id) ? 0xFFFFFFFF : 0xFF000000;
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
            case EffectsClip.GRADE_EXPOSURE -> -4D;
            case EffectsClip.LENS_DISTANCE_FACTOR -> -2D;
            case EffectsClip.GRADE_BRIGHTNESS, EffectsClip.GRADE_CONTRAST, EffectsClip.GRADE_SATURATION,
                EffectsClip.GRADE_VIBRANCE, EffectsClip.GRADE_TEMPERATURE, EffectsClip.GRADE_TINT,
                EffectsClip.LENS_DISTORTION, EffectsClip.ABERRATION_BALANCE -> -1D;
            case EffectsClip.IMPACT_CENTER_X, EffectsClip.IMPACT_CENTER_Y -> -0.5D;
            case EffectsClip.IMPACT_SLASH_WIDTH, EffectsClip.HALFTONE_FOCUS_DISTANCE,
                EffectsClip.HALFTONE_FOCUS_RANGE -> 0.005D;
            case EffectsClip.FOCUS_DISTANCE -> 0.1D;
            case EffectsClip.FOCUS_FSTOP -> 0.001D;
            case EffectsClip.FOCUS_SENSOR -> 1D;
            case EffectsClip.GRADE_LEVELS_GAMMA -> 0.05D;
            case EffectsClip.IMPACT_DEPTH_CUTOFF -> 0.01D;
            case EffectsClip.IMPACT_EDGE_THICKNESS -> 0.2D;
            case EffectsClip.PIXELATE_SIZE -> 1D;
            case EffectsClip.SWIRL_ANGLE -> -3600D;
            case EffectsClip.SWIRL_RADIUS -> 0.01D;
            case EffectsClip.BLOOM_DIRT_SIZE -> 0.1D;
            case EffectsClip.CARTOON_LEVELS, EffectsClip.CARTOON_DOT_SIZE, EffectsClip.SORT_LENGTH -> 1D;
            case EffectsClip.GLITCH_BLOCKS -> 2D;
            case EffectsClip.IMPACT_RAYS_DENSITY -> 4D;
            case EffectsClip.SPEEDLINES_DENSITY -> 8D;
            case EffectsClip.HALFTONE_SCALE -> 20D;
            case EffectsClip.IMPACT_SLASH_ANGLE, EffectsClip.HALFTONE_ANGLE -> -180D;
            case EffectsClip.GRADE_HUE, EffectsClip.ABERRATION_ANGLE, EffectsClip.LETTERBOX_ROTATION,
                EffectsClip.EYE_ROTATION, EffectsClip.GRADIENT_ANGLE -> -360D;
            case EffectsClip.LETTERBOX_OFFSET_X, EffectsClip.LETTERBOX_OFFSET_Y,
                EffectsClip.EYE_OFFSET_X, EffectsClip.EYE_OFFSET_Y -> -4096D;
            default -> 0D;
        };
    }

    public static double max(String id)
    {
        if (EffectsClip.ABERRATION_HARDNESS.equals(id) || EffectsClip.BLOOM_RADIUS.equals(id)
            || EffectsClip.SPEEDLINES_RADIUS.equals(id))
        {
            return 1D;
        }
        if (EffectsClip.IMPACT_BLAST_RADIUS.equals(id) || EffectsClip.UNDERWATER_DISTORTION.equals(id)
            || EffectsClip.BLOOM_THRESHOLD.equals(id))
        {
            return 2D;
        }
        if (EffectsClip.BLOOM_STRENGTH.equals(id))
        {
            return 3D;
        }
        if (EffectsClip.EYE_WIDTH.equals(id) || EffectsClip.GRADE_EXPOSURE.equals(id)
            || EffectsClip.GRADE_LEVELS_GAMMA.equals(id))
        {
            return 4D;
        }
        if (EffectsClip.CARTOON_RADIUS.equals(id))
        {
            return 12D;
        }
        if (EffectsClip.OUTLINE_RADIUS.equals(id))
        {
            return 16D;
        }
        if (id.endsWith("zoom") || id.endsWith("hardness") || id.endsWith("radius") || id.endsWith("radius_x") || id.endsWith("radius_y"))
        {
            return 10D;
        }
        return switch (id)
        {
            case EffectsClip.GRADE_HUE, EffectsClip.ABERRATION_ANGLE, EffectsClip.LETTERBOX_ROTATION,
                EffectsClip.EYE_ROTATION, EffectsClip.GRADIENT_ANGLE -> 360D;
            case EffectsClip.IMPACT_SLASH_ANGLE, EffectsClip.HALFTONE_ANGLE -> 180D;
            case EffectsClip.LETTERBOX_OFFSET_X, EffectsClip.LETTERBOX_OFFSET_Y,
                EffectsClip.EYE_OFFSET_X, EffectsClip.EYE_OFFSET_Y -> 4096D;
            case EffectsClip.FOCUS_DISTANCE, EffectsClip.FOCUS_SHARP -> 1000D;
            case EffectsClip.FOCUS_FSTOP -> 128D;
            case EffectsClip.FOCUS_SENSOR -> 100D;
            case EffectsClip.HALFTONE_SCALE -> 250D;
            case EffectsClip.IMPACT_RAYS_DENSITY, EffectsClip.SPEEDLINES_DENSITY -> 150D;
            case EffectsClip.GRAIN_SIZE, EffectsClip.HEAT_SCALE -> 100D;
            case EffectsClip.PIXELATE_SIZE, EffectsClip.PIXELATE_COLORS, EffectsClip.GLITCH_BLOCKS -> 64D;
            case EffectsClip.HEAT_SPEED, EffectsClip.GLITCH_SPEED, EffectsClip.SPEEDLINES_SPEED -> 20D;
            case EffectsClip.IMPACT_EDGE_THICKNESS -> 5D;
            case EffectsClip.SWIRL_ANGLE -> 3600D;
            case EffectsClip.CARTOON_LEVELS -> 255D;
            case EffectsClip.CARTOON_BRIGHTNESS, EffectsClip.CARTOON_CONTRAST, EffectsClip.CARTOON_EDGES,
                EffectsClip.CARTOON_DOTS, EffectsClip.CARTOON_DOT_SOFTNESS, EffectsClip.OUTLINE_BLEND -> 4D;
            case EffectsClip.CARTOON_DOT_SIZE -> 500D;
            case EffectsClip.BLOOM_DIRT, EffectsClip.BLOOM_DIRT_SIZE, EffectsClip.OUTLINE_STRENGTH, EffectsClip.OUTLINE_NORMAL_FADE -> 10D;
            case EffectsClip.OUTLINE_DEPTH, EffectsClip.OUTLINE_DEPTH_FADE -> 100D;
            case EffectsClip.OUTLINE_NORMAL_THRESHOLD, EffectsClip.SORT_MODE, EffectsClip.GRADE_FILM_CURVE -> 2D;
            case EffectsClip.SORT_DIRECTION -> 3D;
            case EffectsClip.SORT_LENGTH -> 2048D;
            case EffectsClip.IMPACT_CENTER_X, EffectsClip.IMPACT_CENTER_Y -> 1.5D;
            case EffectsClip.IMPACT_SLASH_WIDTH -> 0.5D;
            case EffectsClip.LENS_DISTANCE_FACTOR -> 2D;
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
