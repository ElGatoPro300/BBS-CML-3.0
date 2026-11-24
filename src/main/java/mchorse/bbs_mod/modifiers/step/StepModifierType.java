package mchorse.bbs_mod.modifiers.step;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
import java.util.List;

/**
 * Type of {@link StepModifier}: category Timing, scopes Form and Limb (no Replay: its channels are bindings of any scope), and
 * also usable in the clip workspace.
 */
public class StepModifierType implements IModifierType
{
    public static final Link ID = Link.bbs("step_interpolation");

    /* The compact package track uses the first parameter: keep a float curve (the step) first. */
    private static final List<String> DOPE_TRACKS = List.of("step", "offset", StepGroups.MOVEMENT, StepGroups.POSE, StepGroups.PROCEDURAL, StepGroups.PHYSICS, StepGroups.TRANSFORM, StepGroups.PROPERTIES, StepGroups.TEXTURES, StepGroups.CLIP);

    @Override
    public Link getId()
    {
        return ID;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.TIMING;
    }

    @Override
    public Modifier create()
    {
        return new StepModifier();
    }

    @Override
    public List<String> getAnimatableParams()
    {
        List<String> ids = new ArrayList<>(DOPE_TRACKS);

        ids.add("enabled");

        return ids;
    }

    @Override
    public List<String> getDopeTrackParams()
    {
        return DOPE_TRACKS;
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return StepVariables.ALL;
    }

    /** The Limb scope narrows the Pose group to bones, and its weights are keyed like the other types. */
    @Override
    public boolean supportsKeyedScopeWeights()
    {
        return true;
    }

    @Override
    public List<ModifierScope> getSupportedScopes()
    {
        return List.of(ModifierScope.FORM, ModifierScope.LIMB);
    }

    /** The targets are groups, bindings and bones together, so the bindings are shown in every scope. */
    @Override
    public boolean alwaysShowsBindings()
    {
        return true;
    }

    @Override
    public List<String> getEntityChannelCandidates()
    {
        return StepGroups.MOVEMENT_CHANNELS;
    }

    @Override
    public boolean supportsClipModifiers()
    {
        return true;
    }

    /** The Form scope can also reach the body parts of the form (the option Include body parts). */
    @Override
    public boolean supportsIncludeBodyParts()
    {
        return true;
    }
}
