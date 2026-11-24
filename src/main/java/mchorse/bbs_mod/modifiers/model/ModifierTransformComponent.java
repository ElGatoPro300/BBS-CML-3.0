package mchorse.bbs_mod.modifiers.model;

import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeOverlayChannels;

import java.util.List;

/**
 * Stable ids for transform channels a DATA modifier may target via
 * {@link ModifierComponentMask}. Order is display order, not a bit index.
 * {@link #group} drives inspector row grouping (data-driven UI).
 */
public enum ModifierTransformComponent
{
    TRANSLATE_X("translate_x", "translate", Axis.X),
    TRANSLATE_Y("translate_y", "translate", Axis.Y),
    TRANSLATE_Z("translate_z", "translate", Axis.Z),
    ROTATE_X("rotate_x", "rotate", Axis.X),
    ROTATE_Y("rotate_y", "rotate", Axis.Y),
    ROTATE_Z("rotate_z", "rotate", Axis.Z),
    SCALE_X("scale_x", "scale", Axis.X),
    SCALE_Y("scale_y", "scale", Axis.Y),
    SCALE_Z("scale_z", "scale", Axis.Z),
    PIVOT_X("pivot_x", "pivot", Axis.X),
    PIVOT_Y("pivot_y", "pivot", Axis.Y),
    PIVOT_Z("pivot_z", "pivot", Axis.Z);

    public static final String GROUP_TRANSLATE = "translate";
    public static final String GROUP_ROTATE = "rotate";
    public static final String GROUP_SCALE = "scale";
    public static final String GROUP_PIVOT = "pivot";

    public static final List<ModifierTransformComponent> ALL = List.of(values());

    /** Same strings as {@link KeyframeOverlayChannels#POSE_TRANSFORM_DEFAULT_IDS}. */
    public static final List<String> SHAKE_DEFAULT_IDS = KeyframeOverlayChannels.POSE_TRANSFORM_DEFAULT_IDS;

    /** Same strings as {@link KeyframeOverlayChannels#POSE_TRANSFORM_IDS}. */
    public static final List<String> ALL_IDS = KeyframeOverlayChannels.POSE_TRANSFORM_IDS;

    public final String id;
    public final String group;
    public final Axis axis;

    public static ModifierTransformComponent fromId(String id)
    {
        for (ModifierTransformComponent component : values())
        {
            if (component.id.equals(id))
            {
                return component;
            }
        }

        return null;
    }

    ModifierTransformComponent(String id, String group, Axis axis)
    {
        this.id = id;
        this.group = group;
        this.axis = axis;
    }
}
