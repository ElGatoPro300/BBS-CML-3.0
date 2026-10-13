package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickInteraction;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Host contract for {@link UIModifiersTimelineView}: film replay or animation state.
 */
public interface ModifierTimelineHost
{
    Form getForm();

    ModifierKeyframeMaps getModifierKeyframes();

    /**
     * Film/state-only stack for timeline Add. Never the form stack.
     */
    ModifierStack getContextModifierStack();

    /**
     * Icon distinguishing context-owned tracks (film vs animation state).
     */
    default Icon getContextOwnershipIcon()
    {
        return Icons.FILM;
    }

    default Icon getFormOwnershipIcon()
    {
        return Icons.MORPH;
    }

    Supplier<Integer> getDuration();

    Function<Consumer<Keyframe>, UIKeyframes> createKeyframesView();

    UIElement getEditTarget();

    Supplier<Integer> getEditPanelTopOffset();

    String getUndoId();

    /**
     * Evaluation context for animatable inspector reads (keys vs form defaults).
     */
    default ModifierKeyframeContext getKeyframeContext()
    {
        return ModifierKeyframeContext.FILM_REPLAY;
    }

    default Runnable getPickListener()
    {
        return null;
    }

    /**
     * Shared film Replay track-pick session; {@code null} when the host cannot
     * offer sheet picking (e.g. form editor later uses a value picker).
     */
    default ModifierTrackPickInteraction getTrackPickInteraction()
    {
        return null;
    }

    /**
     * Overlayable replay sheets for the Add-binding list picker (id → sheet).
     * {@code null} when the host has no replay channel set (form PROPERTIES uses
     * form Values instead).
     */
    default Supplier<Map<String, UIKeyframeSheet>> getReplaySheetCandidates()
    {
        return null;
    }

    default void renderBackground(UIContext context, UIKeyframes view)
    {
    }

    default void onModified()
    {
    }
}
