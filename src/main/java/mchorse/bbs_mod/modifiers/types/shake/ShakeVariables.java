package mchorse.bbs_mod.modifiers.types.shake;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableFamily;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.overrides.ModifierTargetOverrides;

import java.util.ArrayList;
import java.util.List;

/**
 * The variables a Shake exposes: the values a rule may override, with the
 * defaults of the basic parameters. A Shake is not a generator, so it has no
 * context variables. Beside its parameters it exposes the scope weights, the
 * weight of each transform component of the mask and a family of per-limb
 * phases ({@code limb.<bone>.phase}); see {@link ModifierTargetOverrides} for
 * what each id changes. Localization keys live under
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

    /* Defaults of a Form-scope Shake; the real ones follow its scope and its keys */
    public static final ExposedVariable WEIGHT_FORM = weight(ModifierTargetOverrides.WEIGHT_FORM, 1D);
    public static final ExposedVariable WEIGHT_LIMB = weight(ModifierTargetOverrides.WEIGHT_LIMB, 0D);
    public static final ExposedVariable WEIGHT_REPLAY = weight(ModifierTargetOverrides.WEIGHT_REPLAY, 0D);

    /** Phase added to the general one on a single limb. */
    public static final ExposedVariable LIMB_PHASE = ExposedVariable.instance(
        "phase", ValueType.FLOAT, 0D, PREFIX + "phase", PREFIX + "limb.description"
    );
    public static final ExposedVariableFamily LIMB = new ExposedVariableFamily(
        "limb", List.of(LIMB_PHASE), PREFIX + "limb.title", PREFIX + "limb.name", PREFIX + "limb.description"
    );

    public static final List<ExposedVariable> ALL = all();

    private ShakeVariables()
    {
    }

    private static List<ExposedVariable> all()
    {
        List<ExposedVariable> all = new ArrayList<>(List.of(AMOUNT, SPEED, PHASE, ENVELOPE, ENABLED, WEIGHT_FORM, WEIGHT_LIMB, WEIGHT_REPLAY));

        for (String component : ModifierTransformComponent.ALL_IDS)
        {
            double selected = ModifierTransformComponent.SHAKE_DEFAULT_IDS.contains(component) ? 1D : 0D;

            all.add(ExposedVariable.instance(
                ModifierTargetOverrides.componentMaskId(component), ValueType.FLOAT, selected, PREFIX + "mask." + component, PREFIX + "mask.description"
            ));
        }

        return List.copyOf(all);
    }

    private static ExposedVariable instance(String id, ValueType type, double defaultValue)
    {
        return ExposedVariable.instance(id, type, defaultValue, PREFIX + id, PREFIX + id + ".description");
    }

    private static ExposedVariable weight(String id, double defaultValue)
    {
        return ExposedVariable.instance(id, ValueType.FLOAT, defaultValue, PREFIX + id, PREFIX + "weight.description");
    }
}
