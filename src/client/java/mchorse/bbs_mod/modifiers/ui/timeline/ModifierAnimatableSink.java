package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;

/**
 * When set on a timeline-mounted {@code UIModifierPanel}, animatable params
 * read/write replay or state keyframes instead of form defaults.
 */
public interface ModifierAnimatableSink
{
    void writeFloat(String paramId, float value);

    float readFloat(String paramId, float formDefault);

    /** Maps for pair-aware scope fallbacks; {@code null} when not timeline-backed. */
    default ModifierKeyframeMaps getMaps()
    {
        return null;
    }

    default void writeBoolean(String paramId, boolean value)
    {
    }

    default boolean readBoolean(String paramId, boolean formDefault)
    {
        return formDefault;
    }

    /** Begin a batched edit (e.g. trackpad drag) for a single undo step. */
    default void beginEdit()
    {
    }

    /** End a batched edit and commit undo. */
    default void endEdit()
    {
    }

    /** True while a batched edit (e.g. trackpad drag) is open. */
    default boolean isEditing()
    {
        return false;
    }
}
