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
     * Serialized parameter ids that may be keyed (maps channels / ownership).
     * Must match child value ids on the modifier instance. Default: none.
     * Expanded dope <em>child</em> rows use {@link #getDopeTrackParams()} instead.
     */
    public default List<String> getAnimatableParams()
    {
        return Collections.emptyList();
    }

    /**
     * Params that appear as expanded dope-sheet <em>child</em> tracks (e.g.
     * Shake {@code amount}, {@code speed}, {@code phase}). Package parent uses {@code enabled}.
     * Mask/scope/targets and nested {@code phase/…} extras are never listed here.
     * Default: {@link #getAnimatableParams()}.
     */
    public default List<String> getDopeTrackParams()
    {
        return this.getAnimatableParams();
    }

    /**
     * Dope track that backs the timeline parent row while the modifier group is
     * folded (its keys, interpolation and values are what the parent shows).
     * Default: the first dope track. Types with an {@code envelope} should return
     * it here and list it <em>last</em> in {@link #getDopeTrackParams()}: the
     * parent row then drives the influence of the whole modifier, and the other
     * tracks keep their own interpolation when the group is expanded.
     *
     * @return a member of {@link #getDopeTrackParams()}, or empty when there is none
     */
    public default String getCompactParam()
    {
        List<String> dope = this.getDopeTrackParams();

        return dope == null || dope.isEmpty() ? "" : dope.get(0);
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
     * Scopes this type may use in the inspector cycle (Replay workspace / form).
     * Default: Form + Limb. Types that support channel/value overlays also list
     * {@link ModifierScope#REPLAY}. Do <em>not</em> list {@link ModifierScope#CLIP}
     * here — Clip workspace forces CLIP via {@link #supportsClipModifiers()}.
     */
    public default List<ModifierScope> getSupportedScopes()
    {
        return List.of(ModifierScope.FORM, ModifierScope.LIMB);
    }

    public default boolean supportsScope(ModifierScope scope)
    {
        return scope != null && this.getSupportedScopes().contains(scope);
    }

    /**
     * Whether this type may be added in the film <em>Clip modifiers</em> workspace.
     * Default: same as supporting {@link ModifierScope#REPLAY}. Override to
     * {@code false} for documented exceptions (see how-to-modifier).
     */
    public default boolean supportsClipModifiers()
    {
        return this.supportsScope(ModifierScope.REPLAY);
    }

    /**
     * Component ids offered in the inspector mask UI for {@code scope}. Empty
     * → no component-mask chrome (e.g. future Leash). Default: none.
     * The UI groups these via {@link mchorse.bbs_mod.modifiers.model.ModifierComponentMaskLayout}
     * (known transform groups + singleton rows for unknown ids).
     * Replay/Properties pose bindings may reuse this list for T/R/S/P toggles.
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
