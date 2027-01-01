package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.folders.ModifierFolders;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierReplayBindingPickLauncher;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickInteraction;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Host contract for {@link UIModifiersTimelineView}: film replay, film clip, or
 * animation state.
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
     * The folders of the context stack (the film side of the folders of the timeline); {@code null} when the host has none (the Clip
     * workspace).
     */
    default ModifierFolders getContextFolders()
    {
        return null;
    }

    /**
     * Film Modifiers timeline Clip workspace (film-owned stack, no form mirror).
     */
    default boolean isClipModifiersWorkspace()
    {
        return false;
    }

    /** The family the timeline shows and adds now. */
    default ModifierFamily getFamily()
    {
        return ModifierFamily.MODIFIER;
    }

    /** Goes to the timeline of a family, for what was added to the one that is not open. */
    default void showFamily(ModifierFamily family)
    {
    }

    /** Goes to where a modifier is seen, if it is not what is open. */
    default void showFamilyOf(Modifier modifier)
    {
        ModifierFamily family = ModifierFamily.of(modifier);

        if (family != this.getFamily() && ModifiersFeatures.isEnabled(family))
        {
            this.showFamily(family);
        }
    }

    /**
     * What owns the stack this host edits: a film replay, the Clip workspace or an animation state. The stack itself
     * refuses the types that do not belong in it; the Add menu leaves them out.
     */
    default ModifierStackKind getStackKind()
    {
        return this.isClipModifiersWorkspace() ? ModifierStackKind.CLIP : ModifierStackKind.REPLAY;
    }

    /**
     * The types this host takes, of both families: the ones of its kind of stack (the Clip workspace also needs
     * {@link IModifierType#supportsClipModifiers()}). The Add menu offers only the ones of {@link #getFamily()}.
     */
    default Predicate<IModifierType> getTypeFilter()
    {
        ModifierStackKind kind = this.getStackKind();
        boolean clip = this.isClipModifiersWorkspace();

        return (type) -> type.supportsStack(kind) && (!clip || type.supportsClipModifiers());
    }

    /**
     * Camera clips for Clip-binding orphan / display-name chrome. {@code null}
     * outside film.
     */
    default Clips getCameraClips()
    {
        return null;
    }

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
        return this.isClipModifiersWorkspace()
            ? ModifierKeyframeContext.FILM_CLIP
            : ModifierKeyframeContext.FILM_REPLAY;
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
     * Film Add-binding wizard launcher; {@code null} when the host uses the form
     * PROPERTIES value picker instead.
     */
    default ModifierReplayBindingPickLauncher getBindingPickLauncher()
    {
        return null;
    }

    default void renderBackground(UIContext context, UIKeyframes view)
    {
    }

    default void onModified()
    {
    }

    /**
     * Runs a write that can change the stack owned by the form (reorder, add,
     * remove, promote). The film host brackets it so the film undo sees the form
     * change as one unmergeable step; other hosts just run it.
     */
    default void editForm(Runnable write)
    {
        write.run();
    }
}
