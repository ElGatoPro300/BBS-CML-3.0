package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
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
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.TIMING;
    }

    /* Its rules change the constraints as they change the modifiers, so it is added in both places */
    @Override
    public ModifierUiCategory getUiCategory(ModifierFamily family)
    {
        return family == ModifierFamily.CONSTRAINT ? ModifierUiCategory.RELATIONSHIP : this.getUiCategory();
    }

    @Override
    public boolean hasVariableTracks()
    {
        return true;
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

    /* The variables it declares are per instance and listed in its own panel; this is the only fixed one. */
    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return List.of(ExposedVariable.instance(
            "enabled", ExposedVariable.ValueType.BOOL, 1D,
            "bbs.ui.forms.editors.modifiers.enabled", "bbs.ui.forms.editors.modifiers.var.variables.enabled.description"
        ));
    }

    /** It adds nothing to the evaluation by itself: its rules read the present. */
    @Override
    public boolean readsOwnTime()
    {
        return false;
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
