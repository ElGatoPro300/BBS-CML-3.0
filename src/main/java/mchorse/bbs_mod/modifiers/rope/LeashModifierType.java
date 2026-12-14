package mchorse.bbs_mod.modifiers.rope;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.resources.Link;

import java.util.List;

/** Type of {@link LeashModifier}. */
public class LeashModifierType extends RopeModifierType
{
    private static final List<ExposedVariable> VARIABLES = RopeVariables.of(new LeashModifier());

    @Override
    public Link getId()
    {
        return LeashModifier.ID;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.GENERATE;
    }

    @Override
    public Modifier create()
    {
        return new LeashModifier();
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return VARIABLES;
    }
}
