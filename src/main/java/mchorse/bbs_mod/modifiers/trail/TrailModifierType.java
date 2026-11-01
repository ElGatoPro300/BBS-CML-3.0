package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableFamily;
import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.resources.Link;

import java.util.List;

/**
 * Type of {@link TrailModifier}. Not registered yet: the panel, strings and the
 * timeline layout arrive with the modifier itself (T2); the render adapter in T1.
 */
public class TrailModifierType implements IModifierType
{
    public static final Link ID = Link.bbs("trail");

    @Override
    public Link getId()
    {
        return ID;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.GENERATE;
    }

    @Override
    public Modifier create()
    {
        return new TrailModifier();
    }

    @Override
    public List<String> getAnimatableParams()
    {
        return List.of("delay", "min_opacity", "freeze", "freeze_interval", "fade_in", "reverse_opacity", "distance", "time_density", "min_distance", "distance_fade", "transition", "enabled_transition", "envelope", "enabled");
    }

    @Override
    public List<String> getDopeTrackParams()
    {
        /* "enabled" is the package row; listing it as a child too would show and sync the same channel twice */
        return List.of("delay", "min_opacity", "freeze", "freeze_interval", "fade_in", "reverse_opacity", "distance", "time_density", "min_distance", "distance_fade", "transition", "enabled_transition", "envelope");
    }

    @Override
    public boolean supportsEnvelope()
    {
        return true;
    }

    /** The planner sets the time of the copies; a rule on the time of the Trail itself would fight it. */
    @Override
    public boolean readsOwnTime()
    {
        return false;
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return TrailVariables.all();
    }

    @Override
    public List<ExposedVariableFamily> getVariableFamilies()
    {
        return List.of(TrailVariables.LIMB);
    }

    @Override
    public List<ModifierScope> getSupportedScopes()
    {
        return List.of(ModifierScope.FORM, ModifierScope.LIMB);
    }

    /** The Include body parts option (propagate) makes the copies of a Form-scope Trail draw the body parts too. */
    @Override
    public boolean reachesBodyPartsInFormScope(Modifier modifier)
    {
        return modifier instanceof TrailModifier trail && trail.propagate.get();
    }

    /** A particle form has no body to leave copies of. */
    @Override
    public ModifierCompatibility evaluateFormSupport(FormCapabilities form)
    {
        return ModifierCompatibility.rejectFormType(form, FormCapabilities.PARTICLE_FORM_TYPE_ID);
    }
}
