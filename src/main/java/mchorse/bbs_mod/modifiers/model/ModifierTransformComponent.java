package mchorse.bbs_mod.modifiers.model;

import java.util.List;

/**
 * Stable ids for transform channels a DATA modifier may target via
 * {@link ModifierComponentMask}. Order is display order, not a bit index.
 */
public enum ModifierTransformComponent
{
    TRANSLATE_X("translate_x"),
    TRANSLATE_Y("translate_y"),
    TRANSLATE_Z("translate_z"),
    ROTATE_X("rotate_x"),
    ROTATE_Y("rotate_y"),
    ROTATE_Z("rotate_z"),
    SCALE_X("scale_x"),
    SCALE_Y("scale_y"),
    SCALE_Z("scale_z"),
    PIVOT_X("pivot_x"),
    PIVOT_Y("pivot_y"),
    PIVOT_Z("pivot_z");

    public static final List<ModifierTransformComponent> ALL = List.of(values());

    public static final List<String> SHAKE_DEFAULT_IDS = List.of(
        TRANSLATE_X.id,
        TRANSLATE_Y.id,
        TRANSLATE_Z.id
    );

    public static final List<String> ALL_IDS = List.of(
        TRANSLATE_X.id, TRANSLATE_Y.id, TRANSLATE_Z.id,
        ROTATE_X.id, ROTATE_Y.id, ROTATE_Z.id,
        SCALE_X.id, SCALE_Y.id, SCALE_Z.id,
        PIVOT_X.id, PIVOT_Y.id, PIVOT_Z.id
    );

    public final String id;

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

    ModifierTransformComponent(String id)
    {
        this.id = id;
    }
}
