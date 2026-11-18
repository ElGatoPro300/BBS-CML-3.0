package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableFamily;

import java.util.List;

/**
 * The variables an Action Overlay exposes: the switch of the whole modifier, and a family of per-slot values
 * ({@code limb.<slot>.<field>}, the slot playing the part the bone plays in the family of the Pose Overlay) that a rule may write
 * on top of what the layers below and the key of the track give. The numbers and switches of an action are written as they are;
 * the animation is an index into the animations of the model sorted by name, 0 meaning no animation. The two strings of an action
 * (sync group, bones) have no variable. Localization keys live under {@code bbs.ui.forms.editors.modifiers.var.overlay_actions.*}.
 */
public final class OverlayActionsVariables
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.var.overlay_actions.";
    private static final String ACTIONS = "bbs.ui.forms.editors.actions.";

    /** The description of the switch. */
    public static final String DESCRIPTION = PREFIX + "param.description";

    public static final ExposedVariable ENABLED = ExposedVariable.instance(
        "enabled", ValueType.BOOL, 1D, "bbs.ui.forms.editors.modifiers.enabled", DESCRIPTION
    );

    public static final String ANIMATION = "animation";

    /** The fields of an action a rule can change, with the value each has when nothing sets it. */
    public static final List<ExposedVariable> FIELDS = List.of(
        field(ANIMATION, ValueType.INT, 0D, PREFIX + "animation"),
        field("speed", ValueType.FLOAT, 1D, ACTIONS + "speed"),
        field("fade", ValueType.FLOAT, 5D, ACTIONS + "fade"),
        field("fade_out", ValueType.FLOAT, -1D, ACTIONS + "fade_out"),
        field("tick", ValueType.INT, 0D, ACTIONS + "tick"),
        field("loop", ValueType.BOOL, 1D, ACTIONS + "loops"),
        field("smooth", ValueType.BOOL, 0D, ACTIONS + "smooth"),
        field("interruptible", ValueType.BOOL, 1D, ACTIONS + "interruptible"),
        field("priority", ValueType.INT, -1D, ACTIONS + "priority")
    );

    public static final ExposedVariableFamily SLOT = new ExposedVariableFamily(
        "action", FIELDS, PREFIX + "slot.title", PREFIX + "slot.name", PREFIX + "slot.description", ExposedVariableFamily.Members.ACTIONS
    );

    public static final List<ExposedVariable> ALL = List.of(ENABLED);

    private OverlayActionsVariables()
    {
    }

    private static ExposedVariable field(String id, ValueType type, double defaultValue, String nameKey)
    {
        return ExposedVariable.instance(id, type, defaultValue, nameKey, PREFIX + "slot.description");
    }
}
