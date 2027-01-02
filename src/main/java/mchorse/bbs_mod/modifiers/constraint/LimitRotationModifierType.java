package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.DopeParamGroup;
import mchorse.bbs_mod.resources.Link;

import java.util.List;

/** Type of {@link LimitRotationModifier}. */
public class LimitRotationModifierType extends ConstraintModifierType
{
    private static final String PREFIX = "bbs.ui.forms.editors.constraints.limit_rotation.";
    private static final List<String> DOPE_PARAMS = List.of(
        "limit_x", "min_x", "max_x", "limit_y", "min_y", "max_y", "limit_z", "min_z", "max_z", "envelope"
    );
    private static final List<DopeParamGroup> GROUPS = List.of(group("x"), group("y"), group("z"));
    private static final List<ExposedVariable> VARIABLES = List.of(
        limit("limit_x"), angle("min_x", -180D), angle("max_x", 180D),
        limit("limit_y"), angle("min_y", -180D), angle("max_y", 180D),
        limit("limit_z"), angle("min_z", -180D), angle("max_z", 180D),
        ExposedVariable.instance("enabled", ValueType.BOOL, 1D, "bbs.ui.forms.editors.modifiers.var.outline.enabled", "bbs.ui.forms.editors.constraints.tip.enabled"),
        ExposedVariable.instance("envelope", ValueType.FLOAT, 1D, "bbs.ui.forms.editors.constraints.influence", "bbs.ui.forms.editors.constraints.tip.influence")
    );

    private static DopeParamGroup group(String axis)
    {
        return new DopeParamGroup("axis_" + axis, List.of("limit_" + axis, "min_" + axis, "max_" + axis));
    }

    private static ExposedVariable limit(String id)
    {
        return ExposedVariable.instance(id, ValueType.BOOL, 0D, PREFIX + id, PREFIX + "tip.limit");
    }

    private static ExposedVariable angle(String id, double value)
    {
        return ExposedVariable.instance(id, ValueType.FLOAT, value, PREFIX + id, PREFIX + "tip.angle");
    }

    @Override
    public Link getId()
    {
        return LimitRotationModifier.ID;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.CONSTRAINT_TRANSFORM;
    }

    @Override
    public Modifier create()
    {
        return new LimitRotationModifier();
    }

    /** The limits are on the angles of a bone: there is nothing in it for a whole form. */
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
