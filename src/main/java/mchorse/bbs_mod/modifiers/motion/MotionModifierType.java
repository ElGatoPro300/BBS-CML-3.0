package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibilityReason;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.registry.IModifierType;

import java.util.ArrayList;
import java.util.List;

/** What the types of the modifiers that follow the motion share: they act on the form or on its limbs, and their tracks come and go with the options of {@link MotionModifier}. */
public abstract class MotionModifierType implements IModifierType
{
    @Override
    public List<String> getAnimatableParams()
    {
        List<String> params = new ArrayList<>(this.getDopeTrackParams());

        params.add("enabled");

        return params;
    }

    /** Every keyed row but the package one. */
    @Override
    public abstract List<String> getDopeTrackParams();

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
    public List<ModifierScope> getSupportedScopes()
    {
        return List.of(ModifierScope.FORM, ModifierScope.LIMB);
    }

    @Override
    public boolean supportsIncludeBodyParts()
    {
        return true;
    }

    /** A form with no body has nothing to act on, but in its body parts. */
    @Override
    public ModifierCompatibility evaluateFormSupport(FormCapabilities form)
    {
        return form == null || form.hasBody() || form.hasBodyParts
            ? ModifierCompatibility.OK
            : new ModifierCompatibility(ModifierCompatibilityReason.INCOMPATIBLE_FORM_TYPE, form.formTypeId);
    }
}
