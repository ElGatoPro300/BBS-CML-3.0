package mchorse.bbs_mod.modifiers.step;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;

import java.util.List;

/** The variables of the Step Interpolation modifier: every keyed parameter (under {@code bbs.ui.forms.editors.modifiers.var.step.*}). */
public final class StepVariables
{
    public static final String PREFIX = "bbs.ui.forms.editors.modifiers.var.step.";

    public static final List<ExposedVariable> ALL = List.of(
        ExposedVariable.prefixed(PREFIX, "step", ValueType.FLOAT, StepClock.DEFAULT_STEP),
        ExposedVariable.prefixed(PREFIX, "offset", ValueType.FLOAT, 0D),
        ExposedVariable.prefixed(PREFIX, StepGroups.MOVEMENT, ValueType.BOOL, 1D),
        ExposedVariable.prefixed(PREFIX, StepGroups.POSE, ValueType.BOOL, 1D),
        ExposedVariable.prefixed(PREFIX, StepGroups.PROCEDURAL, ValueType.BOOL, 1D),
        ExposedVariable.prefixed(PREFIX, StepGroups.PHYSICS, ValueType.BOOL, 1D),
        ExposedVariable.prefixed(PREFIX, StepGroups.TRANSFORM, ValueType.BOOL, 1D),
        ExposedVariable.prefixed(PREFIX, StepGroups.PROPERTIES, ValueType.BOOL, 1D),
        ExposedVariable.prefixed(PREFIX, StepGroups.TEXTURES, ValueType.BOOL, 1D),
        ExposedVariable.prefixed(PREFIX, StepGroups.CLIP, ValueType.BOOL, 1D),
        ExposedVariable.instance("enabled", ValueType.BOOL, 1D, "bbs.ui.forms.editors.modifiers.enabled", "bbs.ui.forms.editors.modifiers.var.color.enabled.description")
    );

    private StepVariables()
    {}

}
