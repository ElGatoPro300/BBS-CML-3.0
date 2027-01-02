package mchorse.bbs_mod.modifiers.registry;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableFamily;
import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerRole;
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

    public ModifierUiCategory getUiCategory();

    /**
     * The category it has in the menu to add of a family, which has the type when the category is one of its own. A type that is of use to
     * both has one in each, and its modifiers keep the family they were added to ({@link Modifier#setFamily}).
     */
    public default ModifierUiCategory getUiCategory(ModifierFamily family)
    {
        return this.getUiCategory();
    }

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
     * Variables this type exposes to rules and formulas: read-only context
     * (e.g. a generator's {@code index}) and writable per-instance values (e.g.
     * a copy's opacity), each with name, type, default and description. More can
     * be added later without changing the type through
     * {@link mchorse.bbs_mod.modifiers.instances.ExposedVariableRegistry}. Every
     * new modifier should document them (see how-to-modifier.md). Default: none.
     */
    public default List<ExposedVariable> getExposedVariables()
    {
        return Collections.emptyList();
    }

    /**
     * Dope params that can be keyed <em>per target</em>: additional tracks of the
     * same param per limb ({@code <param>/limb/…}) and per Replay binding
     * ({@code <param>/bindings/…}). For each one the timeline shows the param as
     * a plain child track while it is alone, and groups it with its per-target
     * tracks (one subgroup, titled with the param's label) once there are two or
     * more tracks. Types declare them when they are registered.
     *
     * @return members of {@link #getDopeTrackParams()} (not a reserved name such
     *         as {@code mask}, {@code scope}, {@code targets}, {@code replay});
     *         empty by default
     */
    public default List<String> getPerTargetParams()
    {
        return Collections.emptyList();
    }

    /**
     * Params that appear as expanded dope-sheet <em>child</em> tracks (e.g.
     * Shake {@code amount}, {@code speed}, {@code phase}). Package parent uses {@code enabled}.
     * Mask/scope/targets and nested {@code phase/…} extras are never listed here.
     * Default: {@link #getAnimatableParams()}.
     *
     * <p><b>Override it when {@code enabled} is animatable</b> (it almost always is): {@code enabled} is the package
     * row, and listing it here as well builds the same channel twice and breaks the column sync (a key dragged to tick 0
     * duplicated). {@code ModifierTypeContractCheck} fails for a type that does not.
     */
    public default List<String> getDopeTrackParams()
    {
        return this.getAnimatableParams();
    }

    /**
     * Sets of dope tracks that the timeline shows as one collapsible subgroup each (the four channels of a color, for
     * instance), folded by default, so the user can fold away a family of tracks. The tracks of a group are members of
     * {@link #getDopeTrackParams()}, no track is in two groups, and the tracks that belong to none stay plain children of the
     * modifier. Default: none.
     */
    public default List<DopeParamGroup> getDopeParamGroups()
    {
        return Collections.emptyList();
    }

    /**
     * Whether the timeline shows the track of a parameter for a modifier: a type whose number of tracks depends on a setting (the colors
     * of a gradient) hides the ones that do not apply. The hidden track keeps its keys. Default: every track of
     * {@link #getDopeTrackParams()} is shown.
     */
    public default boolean showsDopeParam(Modifier modifier, String paramId)
    {
        return true;
    }

    /**
     * A text that changes whenever the set of tracks that {@link #showsDopeParam} lets through changes, so the timeline rebuilds its
     * sheets. Default: empty, for a type whose tracks never change.
     */
    public default String dopeLayoutKey(Modifier modifier)
    {
        return "";
    }

    /**
     * Whether the type reads keyed values of its own (tracks or parameters) at a tick the walk chooses, so a Variables rule can
     * decide that tick through the universal {@code time} variable. It is listed in the catalog and among the rule targets of
     * every such type. Default: true; false for a type that reads no keys (Variables) or sets the time itself (the Trail).
     */
    public default boolean readsOwnTime()
    {
        return true;
    }

    /**
     * Whether the type has the option to do nothing on actors ({@link Modifier#disableOnActors}), which the header of the inspector
     * shows only for the types that give something off a real entity may give too. Default: false.
     */
    public default boolean supportsActorGate()
    {
        return false;
    }

    /**
     * Whether the type reads {@link Modifier#envelope} (a 0 to 1 strength factor). The inspector shows the Envelope
     * row only for a type that does, so no control that does nothing is on screen. A type that returns true also lists
     * {@code envelope} in {@link #getAnimatableParams()} (and in {@link #getDopeTrackParams()}); the stored value stays in
     * the data either way. Default: false.
     */
    public default boolean supportsEnvelope()
    {
        return false;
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
     * Families of per-limb variables of this type ({@code limb.<bone>.<param>}), for
     * values that exist once for every limb of the form. Default: none.
     */
    public default List<ExposedVariableFamily> getVariableFamilies()
    {
        return Collections.emptyList();
    }

    /**
     * Whether the inspector shows the bindings (single channels) in every scope, not only in the ones that are channel
     * overlays. For a type whose targets are a union of groups, bindings and bones. Default: false.
     */
    public default boolean alwaysShowsBindings()
    {
        return false;
    }

    /**
     * Ids of the entity channels (replay channels such as {@code bodyYaw}) the form editor picker offers next to the
     * properties of the form, for a type whose bindings can point at them. Default: none.
     */
    public default List<String> getEntityChannelCandidates()
    {
        return Collections.emptyList();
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
     * Whether a stack of this kind may hold the type. The Add menu of the host and the stack itself both ask, so a type that
     * is not meant for a kind cannot get there by pasting, by a move between owners or by loading saved data. Default: every
     * kind (the clip workspace is still narrowed by {@link #supportsClipModifiers()}). An Overlay lives in the replay only.
     */
    public default boolean supportsStack(ModifierStackKind kind)
    {
        return true;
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

    /**
     * Whether the form itself can show what this type does. It is advisory: the picker still adds the type and the
     * inspector shows a notice instead, because the type may act on a body part of the form that does support it
     * (through the Limb scope). Default: supported.
     */
    public default ModifierCompatibility evaluateFormSupport(FormCapabilities form)
    {
        return ModifierCompatibility.OK;
    }

    /**
     * How the type takes part in the render layers: {@link RenderLayerRole#NONE} (default, no section), an effect that acts on
     * the elements already drawn, a source that produces an element, or both. The inspector shows the render layers section
     * only for the types that are not NONE.
     */
    public default RenderLayerRole getRenderLayerRole()
    {
        return RenderLayerRole.NONE;
    }

    /**
     * Whether the type is made of keyed tracks per bone and per form (an Pose Overlay): the timeline lists them under the
     * modifier and opens its group by default. Default: no.
     */
    public default boolean hasPoseTracks()
    {
        return false;
    }

    /**
     * Whether the type is made of keyed texture tracks per form and per material (a Texture Overlay): the timeline lists them
     * under the modifier and opens its group by default. Default: no.
     */
    public default boolean hasTextureTracks()
    {
        return false;
    }

    /**
     * Whether the type has one keyed track of actions (an Action Overlay): the timeline lists it under the modifier, opens its group by
     * default and shows the fields of a key in the side panel. Default: no.
     */
    public default boolean hasActionsTrack()
    {
        return false;
    }

    /**
     * Whether the type declares variables of its own with a keyed track each (the Variables modifier): the timeline lists those tracks
     * under it. Default: no.
     */
    public default boolean hasVariableTracks()
    {
        return false;
    }

    /**
     * Whether, in the Limb scope, this type has nothing to act on in a form with no limbs or body parts, which the inspector says in a
     * notice (the scope can be chosen all the same). Default: no.
     */
    public default boolean needsLimbsInLimbScope()
    {
        return false;
    }

    /**
     * Whether, in the Form scope, this instance also acts on the body parts of the form (an Outline covers the whole
     * subtree; a Trail copies them with Include body parts). Lets the inspector say that a form that does not show the type
     * itself is still useful through its body parts. Default: no.
     */
    public default boolean reachesBodyPartsInFormScope(Modifier modifier)
    {
        return this.supportsIncludeBodyParts() && modifier.targetFilter.includeBodyParts.get();
    }

    /**
     * Whether the Form scope of this type can also act on the body parts of the form, with the option "Include body parts"
     * ({@link mchorse.bbs_mod.modifiers.model.ModifierTargetFilter#includeBodyParts}). The inspector shows the option for these types only.
     * Default: no.
     */
    public default boolean supportsIncludeBodyParts()
    {
        return false;
    }
}
