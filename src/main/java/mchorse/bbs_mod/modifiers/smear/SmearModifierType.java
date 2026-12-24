package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.GeometryTable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibilityReason;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.motion.MotionTracks;
import mchorse.bbs_mod.modifiers.registry.DopeParamGroup;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Type of {@link SmearModifier}. */
public class SmearModifierType implements IModifierType
{
    /** Every keyed row but the package one. */
    private static final List<String> DOPE_PARAMS = List.of(
        "amount", "max_length", "lead", "squash", MotionTracks.WINDOW,
        "min_speed", "speed_fade", "min_turn", "turn_fade", "manual_x", "manual_y", "manual_z", "envelope"
    );

    public SmearModifierType()
    {
        /* The table is registered when its class is first used: later than the first walk, that one would not collect it */
        Objects.requireNonNull(GeometryTable.CAPABILITY);
    }

    @Override
    public Link getId()
    {
        return SmearModifier.ID;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.DEFORM;
    }

    @Override
    public Modifier create()
    {
        return new SmearModifier();
    }

    @Override
    public List<String> getAnimatableParams()
    {
        List<String> params = new ArrayList<>(DOPE_PARAMS);

        params.add("enabled");

        return params;
    }

    @Override
    public List<String> getDopeTrackParams()
    {
        return DOPE_PARAMS;
    }

    @Override
    public List<DopeParamGroup> getDopeParamGroups()
    {
        return MotionTracks.GROUPS;
    }

    @Override
    public boolean showsDopeParam(Modifier modifier, String paramId)
    {
        return MotionTracks.isUsed(modifier, paramId);
    }

    @Override
    public String dopeLayoutKey(Modifier modifier)
    {
        return MotionTracks.layoutKey(modifier);
    }

    @Override
    public boolean supportsEnvelope()
    {
        return true;
    }

    /** The form and the limbs each have a weight of their own, so the scope can change over the film. */
    @Override
    public boolean supportsKeyedScopeWeights()
    {
        return true;
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return SmearVariables.ALL;
    }

    @Override
    public List<ModifierScope> getSupportedScopes()
    {
        return List.of(ModifierScope.FORM, ModifierScope.LIMB);
    }

    @Override
    public boolean supportsIncludeBodyParts()
    {
        return true;
    }

    /** Only a model is stretched by itself; the rest of the forms go along with the limb of a model they hang from. */
    @Override
    public ModifierCompatibility evaluateFormSupport(FormCapabilities form)
    {
        return form == null || form.formTypeId.isEmpty() || form.formTypeId.equals(FormCapabilities.MODEL_FORM_TYPE_ID)
            ? ModifierCompatibility.OK
            : new ModifierCompatibility(ModifierCompatibilityReason.INCOMPATIBLE_FORM_TYPE, form.formTypeId);
    }
}
