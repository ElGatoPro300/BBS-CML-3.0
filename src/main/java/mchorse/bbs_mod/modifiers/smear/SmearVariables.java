package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableFamily;
import mchorse.bbs_mod.modifiers.motion.MotionVariables;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

import java.util.ArrayList;
import java.util.List;

/** The variables a Smear Frames exposes: every keyed parameter, and some of them by limb. It is not a generator, so it has no context variables. */
public final class SmearVariables
{
    private static final String MODIFIERS = "bbs.ui.forms.editors.modifiers.";
    private static final String PREFIX = MODIFIERS + "smear.";
    private static final String TIP = PREFIX + "tip.";

    public static final List<ExposedVariable> ALL = all(new SmearModifier());

    /** What a limb can have of its own, for the pieces that are there because it was chosen. */
    public static final ExposedVariableFamily LIMB = limb(List.of("amount", "max_length", "lead", "squash", "dissolve", "dissolve_start"));

    private SmearVariables()
    {}

    private static List<ExposedVariable> all(SmearModifier defaults)
    {
        List<ExposedVariable> variables = new ArrayList<>();

        variables.add(variable("amount", ValueType.FLOAT, defaults.amount.get(), MODIFIERS + "amount"));
        variables.add(variable("max_length", ValueType.FLOAT, defaults.maxLength.get(), PREFIX + "max_length"));
        variables.add(variable("lead", ValueType.FLOAT, defaults.lead.get(), PREFIX + "lead"));
        variables.add(variable("squash", ValueType.FLOAT, defaults.squash.get(), PREFIX + "squash"));
        variables.add(variable("entry_time", ValueType.FLOAT, defaults.entryTime.get(), PREFIX + "entry_time"));
        variables.add(variable("noise", ValueType.FLOAT, defaults.noise.get(), PREFIX + "noise"));
        variables.add(noiseSize("x", defaults.noiseScaleX.get()));
        variables.add(noiseSize("y", defaults.noiseScaleY.get()));
        variables.add(noiseSize("z", defaults.noiseScaleZ.get()));
        variables.add(variable("dissolve", ValueType.FLOAT, defaults.dissolve.get(), PREFIX + "dissolve"));
        variables.add(variable("dissolve_start", ValueType.FLOAT, defaults.dissolveStart.get(), PREFIX + "dissolve_start"));
        variables.add(variable("block_size", ValueType.FLOAT, defaults.blockSize.get(), MODIFIERS + "transition_texture.block_size"));
        variables.add(variable("seed", ValueType.FLOAT, defaults.seed.get(), "bbs.ui.camera.panels.effects.seed"));

        for (String param : SmearModifier.PATTERN_PARAMS)
        {
            variables.add(ExposedVariable.instance(param, ValueType.FLOAT, ((ValueFloat) defaults.get(param)).get(), PREFIX + param, TIP + param.substring(0, param.lastIndexOf('_'))));
        }

        variables.add(ExposedVariable.instance("copies", ValueType.INT, defaults.copies.get(), MODIFIERS + "trail.copies", MODIFIERS + "trail.copies_tooltip"));
        variables.add(variable("copy_reach", ValueType.FLOAT, defaults.copyReach.get(), PREFIX + "copies_reach"));
        variables.add(variable("copy_max_separation", ValueType.FLOAT, defaults.copyMaxSeparation.get(), MODIFIERS + "trail.max_separation"));
        variables.add(variable("copy_opacity", ValueType.FLOAT, defaults.copyOpacity.get(), PREFIX + "copies_opacity"));
        variables.add(copySize("x", defaults.copyScaleX.get()));
        variables.add(copySize("y", defaults.copyScaleY.get()));
        variables.add(copySize("z", defaults.copyScaleZ.get()));
        variables.add(variable("copy_dissolve", ValueType.FLOAT, defaults.copyDissolve.get(), PREFIX + "copies_dissolve"));
        variables.add(copyTolerance("min_speed", defaults.copyMinSpeed.get(), MODIFIERS + "motion.tip.min_speed"));
        variables.add(copyTolerance("speed_fade", defaults.copySpeedFade.get(), TIP + "copy_speed_fade"));
        variables.add(copyTolerance("min_turn", defaults.copyMinTurn.get(), MODIFIERS + "motion.tip.min_turn"));
        variables.add(copyTolerance("turn_fade", defaults.copyTurnFade.get(), TIP + "copy_turn_fade"));
        variables.addAll(MotionVariables.of(defaults));
        variables.add(variable("enabled", ValueType.BOOL, 1D, MODIFIERS + "var.outline.enabled"));
        variables.add(variable("envelope", ValueType.FLOAT, 1D, MODIFIERS + "envelope"));

        return List.copyOf(variables);
    }

    private static ExposedVariableFamily limb(List<String> params)
    {
        return new ExposedVariableFamily(
            "limb", ALL.stream().filter((variable) -> params.contains(variable.id())).toList(),
            MODIFIERS + "var.shake.limb.title", MODIFIERS + "var.overlay_pose.limb.name", PREFIX + "limb_description"
        );
    }

    private static ExposedVariable noiseSize(String axis, double value)
    {
        return ExposedVariable.instance("noise_scale_" + axis, ValueType.FLOAT, value, PREFIX + "noise_scale_" + axis, TIP + "noise_scale");
    }

    private static ExposedVariable copySize(String axis, double value)
    {
        return ExposedVariable.instance("copy_scale_" + axis, ValueType.FLOAT, value, PREFIX + "copies_scale_" + axis, TIP + "copy_scale");
    }

    private static ExposedVariable copyTolerance(String id, double value, String tip)
    {
        return ExposedVariable.instance("copy_" + id, ValueType.FLOAT, value, PREFIX + "copies_" + id, tip);
    }

    private static ExposedVariable variable(String id, ValueType type, double value, String name)
    {
        return ExposedVariable.instance(id, type, value, name, TIP + id);
    }
}
