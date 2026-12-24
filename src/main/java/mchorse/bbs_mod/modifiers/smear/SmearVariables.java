package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.motion.MotionVariables;

import java.util.ArrayList;
import java.util.List;

/** The variables a Smear Frames exposes: every keyed parameter. It is not a generator, so it has no context variables. */
public final class SmearVariables
{
    private static final String MODIFIERS = "bbs.ui.forms.editors.modifiers.";
    private static final String PREFIX = MODIFIERS + "smear.";
    private static final String TIP = PREFIX + "tip.";

    public static final List<ExposedVariable> ALL = all(new SmearModifier());

    private SmearVariables()
    {}

    private static List<ExposedVariable> all(SmearModifier defaults)
    {
        List<ExposedVariable> variables = new ArrayList<>();

        variables.add(variable("amount", ValueType.FLOAT, defaults.amount.get(), MODIFIERS + "amount"));
        variables.add(variable("max_length", ValueType.FLOAT, defaults.maxLength.get(), PREFIX + "max_length"));
        variables.add(variable("lead", ValueType.FLOAT, defaults.lead.get(), PREFIX + "lead"));
        variables.add(variable("squash", ValueType.FLOAT, defaults.squash.get(), PREFIX + "squash"));
        variables.add(variable("noise", ValueType.FLOAT, defaults.noise.get(), PREFIX + "noise"));
        variables.add(variable("noise_scale", ValueType.FLOAT, defaults.noiseScale.get(), PREFIX + "noise_scale"));
        variables.add(variable("dissolve", ValueType.FLOAT, defaults.dissolve.get(), PREFIX + "dissolve"));
        variables.add(variable("dissolve_start", ValueType.FLOAT, defaults.dissolveStart.get(), PREFIX + "dissolve_start"));
        variables.add(variable("block_size", ValueType.FLOAT, defaults.blockSize.get(), MODIFIERS + "transition_texture.block_size"));
        variables.add(variable("seed", ValueType.FLOAT, defaults.seed.get(), "bbs.ui.camera.panels.effects.seed"));
        variables.addAll(MotionVariables.of(defaults));
        variables.add(variable("enabled", ValueType.BOOL, 1D, MODIFIERS + "var.outline.enabled"));
        variables.add(variable("envelope", ValueType.FLOAT, 1D, MODIFIERS + "envelope"));

        return List.copyOf(variables);
    }

    private static ExposedVariable variable(String id, ValueType type, double value, String name)
    {
        return ExposedVariable.instance(id, type, value, name, TIP + id);
    }
}
