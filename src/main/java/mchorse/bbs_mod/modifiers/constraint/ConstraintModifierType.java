package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.IModifierType;

import java.util.ArrayList;
import java.util.List;

/** What the types of the constraints share: their family, their influence and where they can be. */
public abstract class ConstraintModifierType implements IModifierType
{
    /** The place along the bone of the target, as a variable. */
    protected static ExposedVariable along()
    {
        return ExposedVariable.instance(ConstraintModifier.ALONG, ValueType.FLOAT, 0D, "bbs.ui.forms.editors.constraints.along", "bbs.ui.forms.editors.constraints.tip.along");
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.CONSTRAINT;
    }

    @Override
    public List<String> getAnimatableParams()
    {
        List<String> params = new ArrayList<>(this.getDopeTrackParams());

        params.add("enabled");

        return params;
    }

    @Override
    public abstract List<String> getDopeTrackParams();

    @Override
    public List<ModifierScope> getSupportedScopes()
    {
        return List.of(ModifierScope.FORM, ModifierScope.LIMB);
    }

    @Override
    public boolean supportsEnvelope()
    {
        return true;
    }

    /** A clip is not in the scene. */
    @Override
    public boolean supportsStack(ModifierStackKind kind)
    {
        return kind != ModifierStackKind.CLIP;
    }
}
