package mchorse.bbs_mod.modifiers.formula;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.IModifierType;

import java.util.List;

/**
 * What the Math and Replace types share: the category and scopes of the Shake, the component mask, and the keyed parameters (the
 * formula, the envelope and the switch). A new subclass says its id and creates its modifier.
 */
public abstract class FormulaModifierType implements IModifierType
{
    private static final List<String> ANIMATABLE = List.of(FormulaModifier.FORMULA, "envelope", "enabled");
    /* The formula first, as the first child of the package row (the compact package track reads the first param) */
    private static final List<String> DOPE_TRACKS = List.of(FormulaModifier.FORMULA, "envelope");

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.TRANSFORM;
    }

    @Override
    public List<String> getAnimatableParams()
    {
        return ANIMATABLE;
    }

    @Override
    public List<String> getDopeTrackParams()
    {
        return DOPE_TRACKS;
    }

    @Override
    public boolean supportsEnvelope()
    {
        return true;
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return FormulaVariables.ALL;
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
