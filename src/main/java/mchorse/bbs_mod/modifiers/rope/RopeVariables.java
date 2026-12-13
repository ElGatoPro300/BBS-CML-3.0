package mchorse.bbs_mod.modifiers.rope;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;

import java.util.ArrayList;
import java.util.List;

/**
 * The variables a rope modifier exposes: every keyed parameter. A rope modifier is not a
 * generator, so it has no context variables. Names that mean the same elsewhere reuse the
 * strings that exist; the descriptions are the tips of the panel.
 */
public final class RopeVariables
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.rope.";
    private static final String TIP = PREFIX + "tip.";
    private static final String OUTLINE = "bbs.ui.forms.editors.modifiers.var.outline.";
    private static final String SECOND = "bbs.ui.forms.editors.modifiers.var.outline_geometry.gradient_2_";
    private static final String POSITION = "bbs.ui.forms.editors.modifiers.var.color.position_";

    private RopeVariables()
    {}

    /** The variables of a type whose defaults are the ones of the given modifier. */
    public static List<ExposedVariable> of(RopeModifier defaults)
    {
        List<ExposedVariable> variables = new ArrayList<>();

        variables.add(variable("curve", ValueType.FLOAT, defaults.curve.get(), "bbs.ui.camera.clips.bbs:curve", "curve"));
        variables.add(variable("style", ValueType.FLOAT, defaults.style.get(), PREFIX + "style", "style"));
        variables.add(variable("segments", ValueType.FLOAT, 0D, PREFIX + "segments", "segments"));
        variables.add(variable("thickness", ValueType.FLOAT, RopeModifier.DEFAULT_THICKNESS, OUTLINE + "thickness", "thickness"));
        variables.add(variable("sag", ValueType.FLOAT, 0D, PREFIX + "sag", "sag"));

        for (String channel : new String[] {"r", "g", "b", "a"})
        {
            variables.add(variable("color_" + channel, ValueType.FLOAT, 1D, OUTLINE + "color_" + channel, "color"));
            variables.add(variable("color2_" + channel, ValueType.FLOAT, 1D, SECOND + channel, "color2"));
        }

        variables.add(variable("hand", ValueType.FLOAT, 0D, PREFIX + "hand", "hand"));
        variables.add(variable("origin_anchor", ValueType.FLOAT, 0D, PREFIX + "origin_anchor", "origin_anchor"));
        variables.add(variable("destination_mode", ValueType.FLOAT, 0D, PREFIX + "destination_mode", "destination_mode"));
        variables.add(variable("destination_anchor", ValueType.FLOAT, 0D, PREFIX + "destination_anchor", "destination_anchor"));
        variables.add(variable("destination_hand", ValueType.FLOAT, 0D, PREFIX + "destination_hand", "destination_hand"));

        for (String axis : new String[] {"x", "y", "z"})
        {
            variables.add(variable("origin_" + axis, ValueType.FLOAT, 0D, PREFIX + "origin_" + axis, "origin_offset"));
            variables.add(variable("offset_" + axis, ValueType.FLOAT, 0D, PREFIX + "offset_" + axis, "offset"));
            variables.add(variable("point_" + axis, ValueType.FLOAT, 0D, POSITION + axis, "point"));
        }

        variables.add(variable("relative", ValueType.BOOL, 0D, PREFIX + "relative_to_form", "relative"));
        variables.add(variable("enabled", ValueType.BOOL, 1D, OUTLINE + "enabled", "enabled"));
        variables.add(variable("envelope", ValueType.FLOAT, 1D, "bbs.ui.forms.editors.modifiers.envelope", "envelope"));

        return List.copyOf(variables);
    }

    /** The variables of a rope and the ones of the bobbers; the picture is an image, which no rule writes. */
    public static List<ExposedVariable> ofFishingLine(FishingLineModifier defaults)
    {
        List<ExposedVariable> variables = new ArrayList<>(of(defaults));

        variables.add(variable("cast_rod", ValueType.BOOL, 0D, PREFIX + "cast_rod", "cast_rod"));
        variables.add(variable("bobber_origin", ValueType.BOOL, 0D, PREFIX + "bobber_origin", "bobber_origin"));
        variables.add(variable("bobber_destination", ValueType.BOOL, 1D, PREFIX + "bobber_destination", "bobber_destination"));
        variables.add(variable("bobber_size", ValueType.FLOAT, FishingLineModifier.DEFAULT_BOBBER_SIZE, PREFIX + "bobber_size", "bobber_size"));

        for (String axis : new String[] {"x", "y", "z"})
        {
            variables.add(variable("bobber_" + axis, ValueType.FLOAT, 0D, PREFIX + "bobber_" + axis, "bobber_offset"));
        }

        variables.add(variable("particle_state", ValueType.FLOAT, 0D, PREFIX + "particle_state", "particle_state"));
        variables.add(variable("life_mode", ValueType.FLOAT, 0D, PREFIX + "life_mode", "life_mode"));
        variables.add(variable("particle_seed", ValueType.FLOAT, 0D, PREFIX + "particle_seed", "particle_seed"));
        variables.add(variable("bobber_dip", ValueType.FLOAT, 0D, PREFIX + "bobber_dip", "bobber_dip"));
        variables.add(variable("splash_chance", ValueType.FLOAT, defaults.splashChance.get(), PREFIX + "splash_chance", "splash_chance"));
        variables.add(variable("splash_near", ValueType.FLOAT, defaults.splashNear.get(), PREFIX + "splash_near", "splash_radius"));
        variables.add(variable("splash_far", ValueType.FLOAT, defaults.splashFar.get(), PREFIX + "splash_far", "splash_radius"));
        variables.add(variable("wake_random", ValueType.BOOL, 1D, PREFIX + "wake_random", "wake_random"));
        variables.add(variable("wake_direction", ValueType.FLOAT, 0D, PREFIX + "wake_direction", "wake_direction"));
        variables.add(variable("wake_distance", ValueType.FLOAT, 0D, PREFIX + "wake_distance", "wake_distance"));
        variables.add(variable("wake_wiggle", ValueType.FLOAT, FishingMotion.WIGGLE, PREFIX + "wake_wiggle", "wake_wiggle"));

        return List.copyOf(variables);
    }

    private static ExposedVariable variable(String id, ValueType type, double value, String name, String tip)
    {
        return ExposedVariable.instance(id, type, value, name, TIP + tip);
    }
}
