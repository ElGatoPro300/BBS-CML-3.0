package mchorse.bbs_mod.modifiers.bevel;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;

import java.util.List;

/** The variables a Bevel exposes: every keyed parameter. */
public final class BevelVariables
{
    private static final String MODIFIERS = "bbs.ui.forms.editors.modifiers.";
    private static final String PREFIX = MODIFIERS + "bevel.";
    private static final String TIP = PREFIX + "tip.";

    public static final List<ExposedVariable> ALL = List.of(
        variable("size", ValueType.FLOAT, new BevelModifier().size.get(), PREFIX + "size"),
        variable("enabled", ValueType.BOOL, 1D, MODIFIERS + "var.outline.enabled"),
        variable("envelope", ValueType.FLOAT, 1D, MODIFIERS + "envelope")
    );

    private BevelVariables()
    {}

    private static ExposedVariable variable(String id, ValueType type, double value, String name)
    {
        return ExposedVariable.instance(id, type, value, name, TIP + id);
    }
}
