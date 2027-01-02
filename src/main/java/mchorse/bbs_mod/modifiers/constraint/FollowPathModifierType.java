package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.DopeParamGroup;
import mchorse.bbs_mod.resources.Link;

import java.util.List;

/** Type of {@link FollowPathModifier}. */
public class FollowPathModifierType extends ConstraintModifierType
{
    private static final String PREFIX = "bbs.ui.forms.editors.constraints.follow_path.";
    private static final List<String> DOPE_PARAMS = List.of(
        ConstraintModifier.TARGET_REPLAY, ConstraintModifier.TARGET_MEMBER, "progress", "distance", "follow", "point_size", "offset_x", "offset_y", "offset_z", "envelope"
    );
    private static final List<DopeParamGroup> GROUPS = List.of(
        new DopeParamGroup("target", List.of(ConstraintModifier.TARGET_REPLAY, ConstraintModifier.TARGET_MEMBER)),
        new DopeParamGroup("offset", List.of("offset_x", "offset_y", "offset_z"))
    );
    private static final List<ExposedVariable> VARIABLES = List.of(
        variable("progress", ValueType.FLOAT, 0D, "progress"),
        variable("distance", ValueType.FLOAT, 0D, "distance"),
        variable("follow", ValueType.BOOL, 1D, "follow"),
        variable("point_size", ValueType.BOOL, 0D, "point_size"),
        variable("offset_x", ValueType.FLOAT, 0D, "offset"),
        variable("offset_y", ValueType.FLOAT, 0D, "offset"),
        variable("offset_z", ValueType.FLOAT, 0D, "offset"),
        ExposedVariable.instance("enabled", ValueType.BOOL, 1D, "bbs.ui.forms.editors.modifiers.var.outline.enabled", "bbs.ui.forms.editors.constraints.tip.enabled"),
        ExposedVariable.instance("envelope", ValueType.FLOAT, 1D, "bbs.ui.forms.editors.constraints.influence", "bbs.ui.forms.editors.constraints.tip.influence")
    );

    private static ExposedVariable variable(String id, ValueType type, double value, String tip)
    {
        return ExposedVariable.instance(id, type, value, PREFIX + id, PREFIX + "tip." + tip);
    }

    @Override
    public Link getId()
    {
        return FollowPathModifier.ID;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.RELATIONSHIP;
    }

    @Override
    public Modifier create()
    {
        return new FollowPathModifier();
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

    /** Of the two ways to advance, only the one that is used. */
    @Override
    public boolean showsDopeParam(Modifier modifier, String paramId)
    {
        boolean advance = paramId.equals("progress") || paramId.equals("distance");

        return !advance || modifier instanceof FollowPathModifier follow && follow.getAdvance().equals(paramId);
    }

    @Override
    public String dopeLayoutKey(Modifier modifier)
    {
        return modifier instanceof FollowPathModifier follow ? follow.getAdvance() : "";
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return VARIABLES;
    }
}
