package mchorse.bbs_mod.modifiers.outline;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;

import java.util.List;

/**
 * The variables an Outline exposes: the values a rule may override, with the
 * defaults of the basic parameters. An Outline is not a generator, so it has no
 * context variables. {@code color} is the packed ARGB as a whole; the four
 * channels are the keyed floats it is made of. Localization keys live under
 * {@code bbs.ui.forms.editors.modifiers.var.outline.*}.
 */
public final class OutlineVariables
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.var.outline.";

    public static final ExposedVariable COLOR = instance("color", ValueType.COLOR, OutlineStyle.DEFAULT_COLOR & 0xFFFFFFFFL);
    public static final ExposedVariable COLOR_R = instance("color_r", ValueType.FLOAT, 1D);
    public static final ExposedVariable COLOR_G = instance("color_g", ValueType.FLOAT, 1D);
    public static final ExposedVariable COLOR_B = instance("color_b", ValueType.FLOAT, 1D);
    public static final ExposedVariable COLOR_A = instance("color_a", ValueType.FLOAT, 1D);
    public static final ExposedVariable THICKNESS = instance("thickness", ValueType.FLOAT, OutlineStyle.DEFAULT_THICKNESS);
    public static final ExposedVariable RAINBOW = instance("rainbow", ValueType.BOOL, 0D);
    public static final ExposedVariable RAINBOW_SPEED = instance("rainbow_speed", ValueType.FLOAT, OutlineStyle.DEFAULT_SPEED);
    public static final ExposedVariable RAINBOW_SCALE = instance("rainbow_scale", ValueType.FLOAT, OutlineStyle.DEFAULT_SCALE);
    public static final ExposedVariable DETERMINISTIC = instance("deterministic", ValueType.BOOL, 1D);
    public static final ExposedVariable ENABLED = instance("enabled", ValueType.BOOL, 1D);

    public static final List<ExposedVariable> ALL = List.of(
        COLOR, COLOR_R, COLOR_G, COLOR_B, COLOR_A, THICKNESS, RAINBOW, RAINBOW_SPEED, RAINBOW_SCALE, DETERMINISTIC, ENABLED
    );

    private OutlineVariables()
    {
    }

    private static ExposedVariable instance(String id, ValueType type, double defaultValue)
    {
        return ExposedVariable.instance(id, type, defaultValue, PREFIX + id, PREFIX + id + ".description");
    }
}
