package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.resources.Link;

import java.util.List;

/**
 * When set on a timeline-mounted {@code UIModifierPanel}, animatable params
 * read/write replay or state keyframes instead of form defaults.
 */
public interface ModifierAnimatableSink
{
    void writeFloat(String paramId, float value);

    /**
     * Clears all keyframes on a path-only float channel ({@code targets/*},
     * etc.) without removing the channel object — preferred for undo via
     * cache/submit. No-op when the channel is missing or already empty.
     */
    default void clearFloatChannel(String paramId)
    {
    }

    /**
     * Takes the image of a keyed track off at the tick of the sink: when that key is the only one of the track it is removed
     * (the track falls back to the default image); with other keys around it, it becomes a key with no image. No-op for a
     * host with no keys.
     */
    default void clearLink(String paramId)
    {
    }

    /** Keys a number at a tick of the host and not at the playhead; a host with no keys does nothing. */
    default void writeFloatAt(String paramId, float tick, float value)
    {
    }

    /** The keys selected in the track of a parameter, each as {tick, value} (a switch is 0 or 1); empty when none is or the host has no keys. */
    default List<float[]> selectedFloatKeys(String paramId)
    {
        return List.of();
    }

    float readFloat(String paramId, float formDefault);

    /** Maps for pair-aware scope fallbacks; {@code null} when not timeline-backed. */
    default ModifierKeyframeMaps getMaps()
    {
        return null;
    }

    /** Playhead tick the sink reads and writes at; 0 when not timeline-backed. */
    default float getTick()
    {
        return 0F;
    }

    /** Keyframe context of the host; form defaults when not timeline-backed. */
    default ModifierKeyframeContext getKeyContext()
    {
        return ModifierKeyframeContext.FORM_DEFAULTS;
    }

    default void writeBoolean(String paramId, boolean value)
    {
    }

    /** Whether the mouse is over the track of a parameter in the timeline; {@code false} when not timeline-backed. */
    default boolean isHovered(String paramId)
    {
        return false;
    }

    /** Whether the key selected in the timeline is one of the track of a parameter; {@code false} when not timeline-backed. */
    default boolean isSelected(String paramId)
    {
        return false;
    }

    /** Keys an image (a link) at the playhead. */
    default void writeLink(String paramId, Link value)
    {
    }

    default Link readLink(String paramId, Link stored)
    {
        return stored;
    }

    /**
     * Gives some float tracks the keys of others, all at once (a color of a gradient that moves, or goes away): the track {@code targets[i]}
     * takes the keys that {@code sources[i]} has now, or none when that is {@code null}. One undo step. A host with no keys does nothing.
     */
    default void remapFloatChannels(List<String> targets, List<String> sources)
    {
    }

    /** Keys a text (the replay a mask follows) at the playhead. */
    default void writeString(String paramId, String value)
    {
    }

    default String readString(String paramId, String stored)
    {
        return stored;
    }

    /**
     * Whether the numeric parameters of this host can follow a field expression ({@code 16 + bbs.global.x}): a film host that
     * reads the variables of the timeline.
     */
    /** Whether the parameter has keys (or a field expression) on its track; the form editor has no tracks. */
    default boolean hasKeys(String paramId)
    {
        return false;
    }

    default boolean supportsExpressions()
    {
        return false;
    }

    /** The expression of a numeric parameter, or an empty string when it has none. */
    default String readExpression(String paramId)
    {
        return "";
    }

    /** Sets the expression of a numeric parameter; an empty text removes it. */
    default void writeExpression(String paramId, String text)
    {
    }

    /** The variables of the timeline a text names that this host cannot read (they read 0); empty when it has no variables. */
    default List<String> unknownVariables(String text)
    {
        return List.of();
    }

    default boolean readBoolean(String paramId, boolean formDefault)
    {
        return formDefault;
    }

    /**
     * The option of a choice to show at the cursor. Between two keys with different options it is the nearer one in the change,
     * never one whose number lies in between.
     */
    default int readChoice(String paramId, int formDefault)
    {
        return Math.round(this.readFloat(paramId, formDefault));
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
