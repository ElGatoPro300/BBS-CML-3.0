package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;

import java.util.List;

/** The variables the modifiers that follow the motion share: every keyed parameter of {@link MotionModifier}, named as the panel names it. */
public final class MotionVariables
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.motion.";
    private static final String TIP = PREFIX + "tip.";

    private MotionVariables()
    {}

    /** The variables of a type whose defaults are the ones of the given modifier. */
    public static List<ExposedVariable> of(MotionModifier defaults)
    {
        return List.of(
            number("window", defaults.window.get(), "window"),
            number("min_speed", defaults.minSpeed.get(), "min_speed"),
            number("speed_fade", defaults.speedFade.get(), "speed_fade"),
            number("min_turn", defaults.minTurn.get(), "min_turn"),
            number("turn_fade", defaults.turnFade.get(), "turn_fade"),
            number("manual_x", defaults.manualX.get(), "manual_vector"),
            number("manual_y", defaults.manualY.get(), "manual_vector"),
            number("manual_z", defaults.manualZ.get(), "manual_vector")
        );
    }

    private static ExposedVariable number(String id, float value, String tip)
    {
        return ExposedVariable.instance(id, ValueType.FLOAT, value, PREFIX + id, TIP + tip);
    }
}
