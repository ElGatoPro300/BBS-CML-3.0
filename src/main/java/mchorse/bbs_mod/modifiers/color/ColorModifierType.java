package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
import java.util.List;

/**
 * What the colour modifier types share: the Appearance category, the Form and Limb scopes, and the lists that follow
 * from their variables (every animatable parameter is a variable; {@code enabled} is the package row, so it is not
 * also a child row).
 */
public abstract class ColorModifierType implements IModifierType
{
    private final Link id;
    private final List<ExposedVariable> variables;

    protected ColorModifierType(Link id, List<ExposedVariable> variables)
    {
        this.id = id;
        this.variables = variables;
    }

    @Override
    public Link getId()
    {
        return this.id;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.APPEARANCE;
    }

    @Override
    public List<String> getAnimatableParams()
    {
        List<String> ids = new ArrayList<>();

        for (ExposedVariable variable : this.variables)
        {
            ids.add(variable.id());
        }

        return ids;
    }

    @Override
    public List<String> getDopeTrackParams()
    {
        List<String> ids = this.getAnimatableParams();

        ids.remove("enabled");

        return ids;
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return this.variables;
    }

    @Override
    public List<ModifierScope> getSupportedScopes()
    {
        return List.of(ModifierScope.FORM, ModifierScope.LIMB);
    }
}
