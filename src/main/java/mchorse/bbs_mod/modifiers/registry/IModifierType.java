package mchorse.bbs_mod.modifiers.registry;

import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.model.ModifierPipelineCategory;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.resources.Link;

import java.util.Collections;
import java.util.List;

/**
 * Common-side definition of a modifier type. Client descriptors (icon, panel)
 * are registered separately.
 */
public interface IModifierType
{
    public Link getId();

    public ModifierPipelineCategory getPipelineCategory();

    public ModifierUiCategory getUiCategory();

    /**
     * Must return a fresh instance whose {@link Modifier#getType()} equals
     * {@link #getId()}.
     */
    public Modifier create();

    /**
     * Serialized parameter ids that appear as keyframe channels / expanded
     * timeline tracks (e.g. {@code amount}, {@code speed}). Must match child
     * value ids on the modifier instance. Default: none.
     */
    public default List<String> getAnimatableParams()
    {
        return Collections.emptyList();
    }

    /**
     * Params that define dope-sheet track ticks (and scope-seed sibling ticks).
     * Default: {@link #getAnimatableParams()}.
     */
    public default List<String> getDopeTrackParams()
    {
        return this.getAnimatableParams();
    }

    /**
     * Component ids that may be keyed as {@code mask/<id>} float weights.
     * Default: same as {@link #getComponentMaskOptions(ModifierScope)} for FORM.
     */
    public default List<String> getAnimatableMaskComponents()
    {
        return this.getComponentMaskOptions(ModifierScope.FORM);
    }

    /**
     * When true, film/animation-state timelines may key {@code scope/form} and
     * {@code scope/limb} float weights. Default: true when mask options exist.
     */
    public default boolean supportsKeyedScopeWeights()
    {
        return !this.getComponentMaskOptions(ModifierScope.FORM).isEmpty()
            || !this.getComponentMaskOptions(ModifierScope.LIMB).isEmpty();
    }

    /**
     * Component ids offered in the inspector mask UI for {@code scope}. Empty
     * → no component-mask chrome (e.g. future Leash). Default: none.
     * The UI groups these via {@link mchorse.bbs_mod.modifiers.model.ModifierComponentMaskLayout}
     * (known transform groups + singleton rows for unknown ids).
     */
    public default List<String> getComponentMaskOptions(ModifierScope scope)
    {
        return Collections.emptyList();
    }

    /**
     * Defaults used when {@link mchorse.bbs_mod.modifiers.model.ModifierComponentMask}
     * is empty (new or legacy instances). Default: none.
     */
    public default List<String> getDefaultComponentMask()
    {
        return Collections.emptyList();
    }

    /**
     * Picker gate against a form capability snapshot. Default: always compatible
     * (types refine this as the matrix lands).
     */
    public default ModifierCompatibility evaluateCompatibility(FormCapabilities form)
    {
        return ModifierCompatibility.OK;
    }
}
