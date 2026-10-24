package mchorse.bbs_mod.modifiers.types.shake;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableFamily;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.resources.Link;

import java.util.List;

public class ShakeModifierType implements IModifierType
{
    public static final Link ID = Link.bbs("shake");

    /* Compact package track uses params.get(0) — keep a float curve (amount) first. */
    private static final List<String> ANIMATABLE = List.of("amount", "speed", "phase", "envelope", "enabled");
    /* Envelope last: a normal child track with its own interpolation, rarely edited. */
    private static final List<String> DOPE_TRACKS = List.of("amount", "speed", "phase", "envelope");

    @Override
    public Link getId()
    {
        return ID;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.TRANSFORM;
    }

    @Override
    public Modifier create()
    {
        return new ShakeModifier();
    }

    @Override
    public List<String> getAnimatableParams()
    {
        return ANIMATABLE;
    }

    @Override
    public List<String> getPerTargetParams()
    {
        return List.of("phase");
    }

    @Override
    public boolean supportsEnvelope()
    {
        return true;
    }

    @Override
    public List<String> getDopeTrackParams()
    {
        return DOPE_TRACKS;
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return ShakeVariables.ALL;
    }

    @Override
    public List<ExposedVariableFamily> getVariableFamilies()
    {
        return List.of(ShakeVariables.LIMB);
    }

    @Override
    public List<ModifierScope> getSupportedScopes()
    {
        return List.of(ModifierScope.FORM, ModifierScope.LIMB, ModifierScope.REPLAY);
    }

    @Override
    public List<String> getComponentMaskOptions(ModifierScope scope)
    {
        return ModifierTransformComponent.ALL_IDS;
    }

    @Override
    public List<String> getDefaultComponentMask()
    {
        return ModifierTransformComponent.SHAKE_DEFAULT_IDS;
    }
}
