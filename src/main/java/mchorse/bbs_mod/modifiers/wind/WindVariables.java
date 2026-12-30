package mchorse.bbs_mod.modifiers.wind;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;

import java.util.List;

/** The variables a Wind exposes: every keyed parameter. */
public final class WindVariables
{
    private static final String MODIFIERS = "bbs.ui.forms.editors.modifiers.";
    private static final String PHYSICS = "bbs.ui.forms.editors.model.physics.";
    private static final String PREFIX = MODIFIERS + "wind.";
    private static final String TIP = PREFIX + "tip.";

    public static final List<ExposedVariable> ALL = all(new WindModifier());

    private WindVariables()
    {}

    private static List<ExposedVariable> all(WindModifier defaults)
    {
        return List.of(
            variable("strength", ValueType.FLOAT, defaults.strength.get(), PHYSICS + "wind_strength"),
            variable("direction", ValueType.FLOAT, defaults.direction.get(), PHYSICS + "wind_direction"),
            variable("speed", ValueType.FLOAT, defaults.speed.get(), MODIFIERS + "speed"),
            variable("gusts", ValueType.FLOAT, defaults.gusts.get(), PREFIX + "gusts"),
            variable("height", ValueType.FLOAT, defaults.height.get(), PREFIX + "height"),
            variable("enabled", ValueType.BOOL, 1D, MODIFIERS + "var.outline.enabled"),
            variable("envelope", ValueType.FLOAT, 1D, MODIFIERS + "envelope")
        );
    }

    private static ExposedVariable variable(String id, ValueType type, double value, String name)
    {
        return ExposedVariable.instance(id, type, value, name, TIP + id);
    }
}
