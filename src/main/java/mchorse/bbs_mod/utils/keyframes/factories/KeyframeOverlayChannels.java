package mchorse.bbs_mod.utils.keyframes.factories;

import java.util.List;

/**
 * Stable Replay/Properties overlay channel ids for keyframe factories.
 * Pose transform ids must stay aligned with
 * {@code mchorse.bbs_mod.modifiers.model.ModifierTransformComponent} string ids.
 */
public final class KeyframeOverlayChannels
{
    /** Single-channel scalar factories (float / double / int / long / bool). */
    public static final String SCALAR = "*";

    public static final List<String> SCALAR_IDS = List.of(SCALAR);

    /**
     * Pose / transform mask channels (T/R/S/P × X/Y/Z). Adding a row here is the
     * factory-side half of supporting a new transform component in Replay.
     */
    public static final List<String> POSE_TRANSFORM_IDS = List.of(
        "translate_x", "translate_y", "translate_z",
        "rotate_x", "rotate_y", "rotate_z",
        "scale_x", "scale_y", "scale_z",
        "pivot_x", "pivot_y", "pivot_z"
    );

    /** Default ON mask for Shake-style pose overlays (translate only). */
    public static final List<String> POSE_TRANSFORM_DEFAULT_IDS = List.of(
        "translate_x", "translate_y", "translate_z"
    );

    public static final float BOOL_THRESHOLD = 0.5F;

    private KeyframeOverlayChannels()
    {
    }
}
