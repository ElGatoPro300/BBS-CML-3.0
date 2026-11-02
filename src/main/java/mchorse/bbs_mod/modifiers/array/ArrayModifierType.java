package mchorse.bbs_mod.modifiers.array;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableFamily;
import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.trail.CopyVariables;
import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
import java.util.List;

/**
 * Type of {@link ArrayModifier}. Not registered yet: the panel, the strings and the render adapters arrive in
 * the next phases, and a registered type would show in the picker before it can be used.
 */
public class ArrayModifierType implements IModifierType
{
    public static final Link ID = Link.bbs("array");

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
        return new ArrayModifier();
    }

    @Override
    public List<String> getAnimatableParams()
    {
        List<String> ids = new ArrayList<>(this.getDopeTrackParams());

        ids.add("enabled");

        return ids;
    }

    @Override
    public List<String> getDopeTrackParams()
    {
        /* "enabled" is the package row; listing it as a child too would show and sync the same channel twice */
        return List.of(
            "fit_type", "count", "length", "relative_x", "relative_y", "relative_z", "constant_x", "constant_y", "constant_z", "offset_space",
            "object_replay", "object_mode", "object_member", "delay", "delay_position", "later_use_copy_time",
            "min_opacity", "reverse_opacity", "fade_in", "shadows", "propagate", "envelope"
        );
    }

    @Override
    public boolean supportsEnvelope()
    {
        return true;
    }

    /** The form and the limbs each get a keyed weight, so the scope can change over the film (as the Shake's does). */
    @Override
    public boolean supportsKeyedScopeWeights()
    {
        return true;
    }

    /** The planner sets the time of the copies; a rule on the time of the Array itself would fight it. */
    @Override
    public boolean readsOwnTime()
    {
        return false;
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return ArrayVariables.all();
    }

    @Override
    public List<ExposedVariableFamily> getVariableFamilies()
    {
        return List.of(CopyVariables.LIMB);
    }

    @Override
    public List<ModifierScope> getSupportedScopes()
    {
        return List.of(ModifierScope.FORM, ModifierScope.LIMB);
    }

    /** The Include body parts option (propagate) makes the copies of a Form-scope Array draw the body parts too. */
    @Override
    public boolean reachesBodyPartsInFormScope(Modifier modifier)
    {
        return modifier instanceof ArrayModifier array && array.propagate.get();
    }

    /** A particle form has no body to leave copies of. */
    @Override
    public ModifierCompatibility evaluateFormSupport(FormCapabilities form)
    {
        return ModifierCompatibility.rejectFormType(form, FormCapabilities.PARTICLE_FORM_TYPE_ID);
    }
}
