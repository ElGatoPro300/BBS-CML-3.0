package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierPipelineCategory;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.resources.Link;

import java.util.List;

public class VariablesModifierType implements IModifierType
{
    public static final Link ID = Link.bbs("variables");

    @Override
    public Link getId()
    {
        return ID;
    }

    @Override
    public ModifierPipelineCategory getPipelineCategory()
    {
        return ModifierPipelineCategory.EXTRA;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.TIMING;
    }

    @Override
    public Modifier create()
    {
        return new VariablesModifier();
    }

    /* Only the package parent (enabled); variable tracks are dynamic, see VariablesModifier. */
    @Override
    public List<String> getAnimatableParams()
    {
        return List.of("enabled");
    }

    @Override
    public List<String> getDopeTrackParams()
    {
        return List.of();
    }

    @Override
    public List<ModifierScope> getSupportedScopes()
    {
        return List.of(ModifierScope.FORM);
    }

    @Override
    public List<String> getComponentMaskOptions(ModifierScope scope)
    {
        return List.of();
    }
}
