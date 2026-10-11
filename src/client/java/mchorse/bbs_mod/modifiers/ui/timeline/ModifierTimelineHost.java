package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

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

    default void renderBackground(UIContext context, UIKeyframes view)
    {
    }

    default void onModified()
    {
    }
}
