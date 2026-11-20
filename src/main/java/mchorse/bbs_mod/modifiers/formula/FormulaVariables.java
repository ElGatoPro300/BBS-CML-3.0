package mchorse.bbs_mod.modifiers.formula;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.overrides.ModifierTargetOverrides;

import java.util.ArrayList;
import java.util.List;

/**
 * The variables the Math and Replace modifiers expose: the same ones as the Shake without its wave (the switch, the envelope, the
 * scope weights and the weight of each component of the mask). The formula itself is a keyed text and no rule or formula can write
 * it. The names are the ones the Shake already has in every language; the three descriptions are their own, under
 * {@code bbs.ui.forms.editors.modifiers.var.formula.*}.
 */
public final class FormulaVariables
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.var.formula.";
    private static final String NAMES = "bbs.ui.forms.editors.modifiers.var.shake.";

    public static final ExposedVariable ENVELOPE = ExposedVariable.instance(
        "envelope", ValueType.FLOAT, 1D, "bbs.ui.forms.editors.modifiers.envelope", PREFIX + "param.description"
    );
    public static final ExposedVariable ENABLED = ExposedVariable.instance(
        "enabled", ValueType.BOOL, 1D, "bbs.ui.forms.editors.modifiers.enabled", PREFIX + "param.description"
    );
    public static final ExposedVariable WEIGHT_FORM = weight(ModifierTargetOverrides.WEIGHT_FORM, 1D);
    public static final ExposedVariable WEIGHT_LIMB = weight(ModifierTargetOverrides.WEIGHT_LIMB, 0D);
    public static final ExposedVariable WEIGHT_REPLAY = weight(ModifierTargetOverrides.WEIGHT_REPLAY, 0D);

    public static final List<ExposedVariable> ALL = all();

    private FormulaVariables()
    {
    }

    private static List<ExposedVariable> all()
    {
        List<ExposedVariable> all = new ArrayList<>(List.of(ENVELOPE, ENABLED, WEIGHT_FORM, WEIGHT_LIMB, WEIGHT_REPLAY));

        for (String component : ModifierTransformComponent.ALL_IDS)
        {
            double selected = ModifierTransformComponent.SHAKE_DEFAULT_IDS.contains(component) ? 1D : 0D;

            all.add(ExposedVariable.instance(
                ModifierTargetOverrides.componentMaskId(component), ValueType.FLOAT, selected, NAMES + "mask." + component, PREFIX + "mask.description"
            ));
        }

        return List.copyOf(all);
    }

    private static ExposedVariable weight(String id, double defaultValue)
    {
        return ExposedVariable.instance(id, ValueType.FLOAT, defaultValue, NAMES + id, PREFIX + "weight.description");
    }
}
