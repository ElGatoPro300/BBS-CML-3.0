package mchorse.bbs_mod.modifiers.types.shake;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;

import java.util.List;

/**
 * The variables a Shake exposes: the values a rule may override, with the
 * defaults of the basic parameters. A Shake is not a generator, so it has no
 * context variables. Localization keys live under
 * {@code bbs.ui.forms.editors.modifiers.var.shake.*}.
 */
public final class ShakeVariables
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.var.shake.";

    public static final ExposedVariable AMOUNT = instance("amount", ValueType.FLOAT, 0D);
    public static final ExposedVariable SPEED = instance("speed", ValueType.FLOAT, 1D);
    public static final ExposedVariable PHASE = instance("phase", ValueType.FLOAT, 0D);
    public static final ExposedVariable ENVELOPE = instance("envelope", ValueType.FLOAT, 1D);
    public static final ExposedVariable ENABLED = instance("enabled", ValueType.BOOL, 1D);

    public static final List<ExposedVariable> ALL = List.of(AMOUNT, SPEED, PHASE, ENVELOPE, ENABLED);

    private ShakeVariables()
    {
    }

    private static ExposedVariable instance(String id, ValueType type, double defaultValue)
    {
        return ExposedVariable.instance(id, type, defaultValue, PREFIX + id, PREFIX + id + ".description");
    }
}
