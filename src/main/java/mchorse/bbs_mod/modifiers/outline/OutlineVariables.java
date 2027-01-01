package mchorse.bbs_mod.modifiers.outline;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradientStops;
import mchorse.bbs_mod.modifiers.outlinepercube.OutlinePerCube;

import java.util.ArrayList;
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

    public static final ExposedVariable COLOR = ExposedVariable.prefixed(PREFIX, "color", ValueType.COLOR, OutlineStyle.DEFAULT_COLOR & 0xFFFFFFFFL);
    public static final ExposedVariable COLOR_R = ExposedVariable.prefixed(PREFIX, "color_r", ValueType.FLOAT, 1D);
    public static final ExposedVariable COLOR_G = ExposedVariable.prefixed(PREFIX, "color_g", ValueType.FLOAT, 1D);
    public static final ExposedVariable COLOR_B = ExposedVariable.prefixed(PREFIX, "color_b", ValueType.FLOAT, 1D);
    public static final ExposedVariable COLOR_A = ExposedVariable.prefixed(PREFIX, "color_a", ValueType.FLOAT, 1D);
    public static final ExposedVariable THICKNESS = ExposedVariable.prefixed(PREFIX, "thickness", ValueType.FLOAT, OutlineStyle.DEFAULT_THICKNESS);
    /** The same parameter as the one of the Geometry outline, so it has its name and description. */
    public static final ExposedVariable PER_CUBE = ExposedVariable.instance(OutlinePerCube.PARAM, ValueType.FLOAT, OutlinePerCube.AROUND_FORM, "bbs.ui.forms.editors.modifiers.var.outline_geometry.per_cube", "bbs.ui.forms.editors.modifiers.var.outline_geometry.per_cube.description");
    public static final ExposedVariable RAINBOW = ExposedVariable.prefixed(PREFIX, "rainbow", ValueType.BOOL, 0D);
    public static final ExposedVariable RAINBOW_SPEED = ExposedVariable.prefixed(PREFIX, "rainbow_speed", ValueType.FLOAT, OutlineStyle.DEFAULT_SPEED);
    public static final ExposedVariable RAINBOW_SCALE = ExposedVariable.prefixed(PREFIX, "rainbow_scale", ValueType.FLOAT, OutlineStyle.DEFAULT_SCALE);
    public static final ExposedVariable DETERMINISTIC = ExposedVariable.prefixed(PREFIX, "deterministic", ValueType.BOOL, 1D);
    public static final ExposedVariable ENABLED = ExposedVariable.prefixed(PREFIX, "enabled", ValueType.BOOL, 1D);

    /** The parts of every color of the gradient (colors from 1), then its scale, angle and offset on the screen. */
    public static final List<ExposedVariable> GRADIENT = gradient();

    public static final List<ExposedVariable> ALL = all();

    private OutlineVariables()
    {
    }

    /**
     * The colors of the gradient are the ones of the Geometry outline (same ids, same meaning), so they share its names and descriptions; the
     * scale, the angle and the offset are the screen ones and have their own.
     */
    private static List<ExposedVariable> gradient()
    {
        String geometry = "bbs.ui.forms.editors.modifiers.var.outline_geometry.";
        List<ExposedVariable> variables = new ArrayList<>();

        for (int stop = 0; stop < OutlineGradient.MAX_STOPS; stop++)
        {
            for (int part = 0; part < OutlineGradientStops.PARTS.length; part++)
            {
                String id = OutlineGradientStops.paramId(stop, part);

                variables.add(ExposedVariable.instance(id, ValueType.FLOAT, OutlineGradientStops.defaultOf(stop, part), geometry + id, geometry + "gradient_color_" + OutlineGradientStops.PARTS[part] + ".description"));
            }
        }

        variables.add(ExposedVariable.prefixed(PREFIX, OutlineModifier.GRADIENT_SCALE, ValueType.FLOAT, OutlineModifier.DEFAULT_GRADIENT_SCALE));
        variables.add(ExposedVariable.prefixed(PREFIX, OutlineModifier.GRADIENT_ANGLE, ValueType.FLOAT, OutlineModifier.DEFAULT_GRADIENT_ANGLE));
        variables.add(ExposedVariable.prefixed(PREFIX, OutlineModifier.GRADIENT_OFFSET, ValueType.FLOAT, 0D));

        return List.copyOf(variables);
    }

    private static List<ExposedVariable> all()
    {
        List<ExposedVariable> variables = new ArrayList<>(List.of(
            COLOR, COLOR_R, COLOR_G, COLOR_B, COLOR_A, THICKNESS, PER_CUBE, RAINBOW, RAINBOW_SPEED, RAINBOW_SCALE, DETERMINISTIC, ExposedVariable.envelope(), ENABLED
        ));

        variables.addAll(GRADIENT);

        return List.copyOf(variables);
    }

}
