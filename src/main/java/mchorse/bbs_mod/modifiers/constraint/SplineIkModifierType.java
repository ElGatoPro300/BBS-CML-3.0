package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.DopeParamGroup;
import mchorse.bbs_mod.resources.Link;

import java.util.List;

/** Type of {@link SplineIkModifier}. */
public class SplineIkModifierType extends ConstraintModifierType
{
    private static final String PREFIX = "bbs.ui.forms.editors.constraints.spline_ik.";
    private static final List<String> DOPE_PARAMS = List.of(
        ConstraintModifier.TARGET_REPLAY, ConstraintModifier.TARGET_MEMBER, "keep_place", "stretch", "even", "point_size", "twist", "envelope"
    );
    private static final List<DopeParamGroup> GROUPS = List.of(
        new DopeParamGroup("target", List.of(ConstraintModifier.TARGET_REPLAY, ConstraintModifier.TARGET_MEMBER))
    );
    private static final List<ExposedVariable> VARIABLES = List.of(
        variable("keep_place", ValueType.BOOL),
        variable("stretch", ValueType.BOOL),
        variable("even", ValueType.BOOL),
        variable("point_size", ValueType.BOOL),
        variable("twist", ValueType.FLOAT),
        ExposedVariable.instance("enabled", ValueType.BOOL, 1D, "bbs.ui.forms.editors.modifiers.var.outline.enabled", "bbs.ui.forms.editors.constraints.tip.enabled"),
        ExposedVariable.instance("envelope", ValueType.FLOAT, 1D, "bbs.ui.forms.editors.constraints.influence", "bbs.ui.forms.editors.constraints.tip.influence")
    );

    private static ExposedVariable variable(String id, ValueType type)
    {
        return ExposedVariable.instance(id, type, 0D, PREFIX + id, PREFIX + "tip." + id);
    }

    @Override
    public Link getId()
    {
        return SplineIkModifier.ID;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.TRACKING;
    }

    @Override
    public Modifier create()
    {
        return new SplineIkModifier();
    }

    /** It bends bones: there is nothing in it for a whole form. */
    @Override
    public List<ModifierScope> getSupportedScopes()
    {
        return List.of(ModifierScope.LIMB);
    }

    @Override
    public List<String> getDopeTrackParams()
    {
        return DOPE_PARAMS;
    }

    @Override
    public List<DopeParamGroup> getDopeParamGroups()
    {
        return GROUPS;
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return VARIABLES;
    }
}
