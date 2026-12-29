package mchorse.bbs_mod.modifiers.motionlines;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableFamily;
import mchorse.bbs_mod.modifiers.motion.MotionVariables;

import java.util.ArrayList;
import java.util.List;

/** The variables a Motion Lines exposes: every keyed parameter, and some of them by limb. Its lines are not copies of the form, so none of them has variables of its own. */
public final class MotionLinesVariables
{
    private static final String MODIFIERS = "bbs.ui.forms.editors.modifiers.";
    private static final String PREFIX = MODIFIERS + "motion_lines.";
    private static final String TIP = PREFIX + "tip.";

    public static final List<ExposedVariable> ALL = all(new MotionLinesModifier());

    /** What a limb can have of its own, for the pieces that are there because it was chosen. */
    public static final ExposedVariableFamily LIMB = new ExposedVariableFamily(
        "limb", ALL.stream().filter((variable) -> isOfLimb(variable.id())).toList(),
        MODIFIERS + "var.shake.limb.title", MODIFIERS + "var.overlay_pose.limb.name", PREFIX + "limb_description"
    );

    /** How the lines are; how they look at the motion and their seed are the same for all. */
    private static boolean isOfLimb(String id)
    {
        return id.startsWith("start_color_") || id.startsWith("end_color_") || id.startsWith("spread_") || List.of("count", "length", "max_length", "length_random", "width", "taper", "gap").contains(id);
    }

    private MotionLinesVariables()
    {}

    private static List<ExposedVariable> all(MotionLinesModifier defaults)
    {
        List<ExposedVariable> variables = new ArrayList<>();

        variables.add(number("count", defaults.count.get(), MODIFIERS + "var.count"));
        variables.add(number("length", defaults.length.get(), MODIFIERS + "array.length"));
        variables.add(number("max_length", defaults.maxLength.get(), MODIFIERS + "smear.max_length"));
        variables.add(number("length_random", defaults.lengthRandom.get(), PREFIX + "length_random"));
        variables.add(number("seed", defaults.seed.get(), "bbs.ui.camera.panels.effects.seed"));
        variables.add(number("width", defaults.width.get(), MODIFIERS + "transition_texture.wave_width"));
        variables.add(number("taper", defaults.taper.get(), PREFIX + "taper"));
        variables.add(spread("x", defaults.spreadX.get()));
        variables.add(spread("y", defaults.spreadY.get()));
        variables.add(spread("z", defaults.spreadZ.get()));
        variables.add(number("gap", defaults.gap.get(), PREFIX + "gap"));

        for (String channel : new String[] {"r", "g", "b", "a"})
        {
            variables.add(color("start_color", channel, 1F));
            variables.add(color("end_color", channel, channel.equals("a") ? defaults.endColorA.get() : 1F));
        }

        variables.addAll(MotionVariables.of(defaults));
        variables.add(ExposedVariable.instance("enabled", ValueType.BOOL, 1D, MODIFIERS + "var.outline.enabled", TIP + "enabled"));
        variables.add(number("envelope", 1F, MODIFIERS + "envelope"));

        return List.copyOf(variables);
    }

    private static ExposedVariable number(String id, float value, String name)
    {
        return ExposedVariable.instance(id, ValueType.FLOAT, value, name, TIP + id);
    }

    private static ExposedVariable spread(String axis, float value)
    {
        return ExposedVariable.instance("spread_" + axis, ValueType.FLOAT, value, PREFIX + "spread_" + axis, TIP + "spread");
    }

    private static ExposedVariable color(String id, String channel, float value)
    {
        return ExposedVariable.instance(id + "_" + channel, ValueType.FLOAT, value, PREFIX + id + "_" + channel, TIP + id);
    }
}
