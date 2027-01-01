package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;

import java.util.ArrayList;
import java.util.List;

/**
 * The variables of the colour modifiers: every animatable parameter, with the default of a new modifier (all of them
 * neutral). Names live under {@code bbs.ui.forms.editors.modifiers.var.color.<id>}; the descriptions are shared by
 * the parameters that mean the same thing.
 */
public final class ColorVariables
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.var.color.";

    public static final List<ExposedVariable> GRADE = List.of(
        param("brightness", ValueType.FLOAT, 0D, "grade"),
        param("contrast", ValueType.FLOAT, 1D, "grade"),
        param("hue", ValueType.FLOAT, 0D, "grade"),
        param("saturation", ValueType.FLOAT, 1D, "grade"),
        ExposedVariable.envelope(),
        enabled()
    );

    public static final List<ExposedVariable> TINT = List.of(
        param("color_r", ValueType.FLOAT, 1D, "channel"),
        param("color_g", ValueType.FLOAT, 1D, "channel"),
        param("color_b", ValueType.FLOAT, 1D, "channel"),
        param("strength", ValueType.FLOAT, 1D, "strength"),
        ExposedVariable.envelope(),
        enabled()
    );

    public static final List<ExposedVariable> PAINT = List.of(
        param("color_r", ValueType.FLOAT, 1D, "channel"),
        param("color_g", ValueType.FLOAT, 1D, "channel"),
        param("color_b", ValueType.FLOAT, 1D, "channel"),
        param("intensity", ValueType.FLOAT, 0D, "intensity"),
        param("luminous", ValueType.BOOL, 0D, "luminous"),
        ExposedVariable.envelope(),
        enabled()
    );

    public static final List<ExposedVariable> GLOW = List.of(
        param("color_r", ValueType.FLOAT, 1D, "channel"),
        param("color_g", ValueType.FLOAT, 1D, "channel"),
        param("color_b", ValueType.FLOAT, 1D, "channel"),
        param("intensity", ValueType.FLOAT, 0D, "intensity"),
        param("radius", ValueType.FLOAT, 0D, "radius"),
        ExposedVariable.envelope(),
        enabled()
    );

    public static final List<ExposedVariable> ALPHA = List.of(
        param("alpha", ValueType.FLOAT, 1D, "alpha"),
        ExposedVariable.envelope(),
        enabled()
    );

    public static final List<ExposedVariable> MASK = mask();

    private ColorVariables()
    {
    }

    private static List<ExposedVariable> mask()
    {
        List<ExposedVariable> all = new ArrayList<>();

        for (String kind : List.of("position", "rotation", "size", "pivot"))
        {
            double neutral = kind.equals("size") ? 1D : 0D;

            for (String axis : List.of("x", "y", "z"))
            {
                all.add(param(kind + "_" + axis, ValueType.FLOAT, neutral, "mask"));
            }
        }

        all.add(param("softness", ValueType.FLOAT, 0D, "mask"));
        all.add(param("strength", ValueType.FLOAT, 1D, "strength"));
        all.add(param("invert", ValueType.BOOL, 0D, "mask"));
        all.add(param("anchor_bottom", ValueType.BOOL, 0D, "mask"));
        all.add(param("particle_vertex", ValueType.BOOL, 0D, "mask"));
        all.add(param("replay_rotation", ValueType.BOOL, 0D, "mask"));
        all.add(enabled());

        return List.copyOf(all);
    }

    private static ExposedVariable param(String id, ValueType type, double defaultValue, String description)
    {
        return ExposedVariable.instance(id, type, defaultValue, PREFIX + id, PREFIX + description + ".description");
    }

    private static ExposedVariable enabled()
    {
        return ExposedVariable.instance(
            "enabled", ValueType.BOOL, 1D, "bbs.ui.forms.editors.modifiers.enabled", PREFIX + "enabled.description"
        );
    }
}
