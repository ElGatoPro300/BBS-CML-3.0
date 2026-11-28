package mchorse.bbs_mod.modifiers.material;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;

import java.util.List;

/**
 * Exposed variables of {@link MaterialModifier}: every animatable parameter of the modifier.
 */
public final class MaterialVariables
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.var.material.";
    private static final String COLOR_PREFIX = "bbs.ui.forms.editors.modifiers.var.color.";

    public static final List<ExposedVariable> ALL = List.of(
        variable("smoothness", ValueType.FLOAT, 0D, PREFIX + "smoothness", PREFIX + "smoothness.description"),
        variable("metallic", ValueType.FLOAT, 0D, PREFIX + "metallic", PREFIX + "metallic.description"),
        variable("sss", ValueType.FLOAT, 0D, PREFIX + "sss", PREFIX + "sss.description"),
        variable("emission", ValueType.FLOAT, 0D, PREFIX + "emission", PREFIX + "emission.description"),
        variable("relief", ValueType.FLOAT, 0D, PREFIX + "relief", PREFIX + "relief.description"),
        ExposedVariable.instanceEnum("culling", MaterialCulling.OPTIONS, 0, PREFIX + "culling", PREFIX + "culling.description"),
        variable("envelope", ValueType.FLOAT, 1D, "bbs.ui.forms.editors.modifiers.envelope", PREFIX + "envelope.description"),
        variable("enabled", ValueType.BOOL, 1D, "bbs.ui.forms.editors.modifiers.enabled", COLOR_PREFIX + "enabled.description")
    );

    private MaterialVariables()
    {}

    private static ExposedVariable variable(String id, ValueType type, double defaultValue, String nameKey, String descriptionKey)
    {
        return ExposedVariable.instance(id, type, defaultValue, nameKey, descriptionKey);
    }
}
