package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.DopeParamGroup;
import mchorse.bbs_mod.resources.Link;

import java.util.List;

/** Type of {@link LookAtModifier}. */
public class LookAtModifierType extends ConstraintModifierType
{
    private static final String PREFIX = "bbs.ui.forms.editors.constraints.look_at.";
    private static final List<String> SLIDE = List.of("travel", "min_x", "max_x", "min_y", "max_y");
    private static final List<String> DOPE_PARAMS = List.of(
        ConstraintModifier.TARGET_REPLAY, ConstraintModifier.TARGET_MEMBER, ConstraintModifier.ALONG, "limit", "offset_x", "offset_y", "offset_z", "travel", "min_x", "max_x", "min_y", "max_y", "envelope"
    );
    private static final List<DopeParamGroup> GROUPS = List.of(
        new DopeParamGroup("target", List.of(ConstraintModifier.TARGET_REPLAY, ConstraintModifier.TARGET_MEMBER, ConstraintModifier.ALONG)),
        new DopeParamGroup("offset", List.of("offset_x", "offset_y", "offset_z")),
        new DopeParamGroup("slide", SLIDE)
    );
    private static final List<ExposedVariable> VARIABLES = List.of(
        variable("limit", 180D, "limit"),
        variable("offset_x", 0D, "offset"),
        variable("offset_y", 0D, "offset"),
        variable("offset_z", 0D, "offset"),
        along(),
        variable("travel", 3D, "travel"),
        variable("min_x", -1D, "sides"),
        variable("max_x", 1D, "sides"),
        variable("min_y", -1D, "heights"),
        variable("max_y", 1D, "heights"),
        ExposedVariable.instance("enabled", ValueType.BOOL, 1D, "bbs.ui.forms.editors.modifiers.var.outline.enabled", "bbs.ui.forms.editors.constraints.tip.enabled"),
        ExposedVariable.instance("envelope", ValueType.FLOAT, 1D, "bbs.ui.forms.editors.constraints.influence", "bbs.ui.forms.editors.constraints.tip.influence")
    );

    private static ExposedVariable variable(String id, double value, String tip)
    {
        return ExposedVariable.instance(id, ValueType.FLOAT, value, PREFIX + id, PREFIX + "tip." + tip);
    }

    @Override
    public Link getId()
    {
        return LookAtModifier.ID;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.TRACKING;
    }

    @Override
    public Modifier create()
    {
        return new LookAtModifier();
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

    /** What slides does not turn, so it has the limits of the slide in place of the one of the turn. */
    @Override
    public boolean showsDopeParam(Modifier modifier, String paramId)
    {
        boolean slides = modifier instanceof LookAtModifier look && look.getWay() == LookAtWay.SLIDE;

        return paramId.equals("limit") ? !slides : slides || !SLIDE.contains(paramId);
    }

    @Override
    public String dopeLayoutKey(Modifier modifier)
    {
        return modifier instanceof LookAtModifier look && look.getWay() == LookAtWay.SLIDE ? "slide" : "";
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return VARIABLES;
    }
}
