package mchorse.bbs_mod.modifiers.step;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;

import java.util.List;

/** The variables of the Step Interpolation modifier: every keyed parameter (under {@code bbs.ui.forms.editors.modifiers.var.step.*}). */
public final class StepVariables
{
    public static final String PREFIX = "bbs.ui.forms.editors.modifiers.var.step.";

    public static final List<ExposedVariable> ALL = List.of(
        variable("step", ValueType.FLOAT, StepClock.DEFAULT_STEP),
        variable("offset", ValueType.FLOAT, 0D),
        variable(StepGroups.MOVEMENT, ValueType.BOOL, 1D),
        variable(StepGroups.POSE, ValueType.BOOL, 1D),
        variable(StepGroups.PROCEDURAL, ValueType.BOOL, 1D),
        variable(StepGroups.PHYSICS, ValueType.BOOL, 1D),
        variable(StepGroups.TRANSFORM, ValueType.BOOL, 1D),
        variable(StepGroups.PROPERTIES, ValueType.BOOL, 1D),
        variable(StepGroups.TEXTURES, ValueType.BOOL, 1D),
        variable(StepGroups.CLIP, ValueType.BOOL, 1D),
        ExposedVariable.instance("enabled", ValueType.BOOL, 1D, "bbs.ui.forms.editors.modifiers.enabled", "bbs.ui.forms.editors.modifiers.var.color.enabled.description")
    );

    private StepVariables()
    {}

    private static ExposedVariable variable(String id, ValueType type, double defaultValue)
    {
        return ExposedVariable.instance(id, type, defaultValue, PREFIX + id, PREFIX + id + ".description");
    }
}
