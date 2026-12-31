package mchorse.bbs_mod.modifiers.spring;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;

import java.util.List;

/** The variables a Spring exposes: every keyed parameter. */
public final class SpringVariables
{
    private static final String MODIFIERS = "bbs.ui.forms.editors.modifiers.";
    private static final String PREFIX = MODIFIERS + "spring.";
    private static final String TIP = PREFIX + "tip.";

    public static final List<ExposedVariable> ALL = all(new SpringModifier());

    private SpringVariables()
    {}

    private static List<ExposedVariable> all(SpringModifier defaults)
    {
        return List.of(
            variable("speed", ValueType.FLOAT, defaults.speed.get(), MODIFIERS + "speed", "speed"),
            variable("bounce", ValueType.FLOAT, defaults.bounce.get(), PREFIX + "bounce", "bounce"),
            variable("position_x", ValueType.FLOAT, defaults.positionX.get(), PREFIX + "position_x", "position"),
            variable("position_y", ValueType.FLOAT, defaults.positionY.get(), PREFIX + "position_y", "position"),
            variable("position_z", ValueType.FLOAT, defaults.positionZ.get(), PREFIX + "position_z", "position"),
            variable("turn", ValueType.FLOAT, defaults.turn.get(), "bbs.ui.keyframes.track_group.rotation", "turn"),
            variable("size", ValueType.FLOAT, defaults.size.get(), PREFIX + "size", "size"),
            variable("max_distance", ValueType.FLOAT, defaults.maxDistance.get(), PREFIX + "max_distance", "max_distance"),
            variable("chain_delay", ValueType.FLOAT, defaults.chainDelay.get(), PREFIX + "chain_delay", "chain_delay"),
            variable("enabled", ValueType.BOOL, 1D, MODIFIERS + "var.outline.enabled", "enabled"),
            variable("envelope", ValueType.FLOAT, 1D, MODIFIERS + "envelope", "envelope")
        );
    }

    private static ExposedVariable variable(String id, ValueType type, double value, String name, String tip)
    {
        return ExposedVariable.instance(id, type, value, name, TIP + tip);
    }
}
