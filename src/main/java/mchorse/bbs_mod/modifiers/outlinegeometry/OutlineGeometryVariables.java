package mchorse.bbs_mod.modifiers.outlinegeometry;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;

import java.util.ArrayList;
import java.util.List;

/**
 * The variables an Outline (Geometry) exposes: the values a rule may override, with the defaults of the basic
 * parameters. It is not a generator, so it has no context variables. {@code color} is the packed ARGB of the main color
 * as a whole; the four channels are the keyed floats it is made of. The color of each of the six sides is exposed as its
 * four channels ({@code face_<side>_<channel>}); the mode and the filters are stored values that no rule reaches.
 * Localization keys live under {@code bbs.ui.forms.editors.modifiers.var.outline_geometry.*}; the four channels of every
 * side share one description each ({@code face_color_<channel>.description}).
 */
public final class OutlineGeometryVariables
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.var.outline_geometry.";

    public static final ExposedVariable COLOR = instance("color", ValueType.COLOR, OutlineGeometryStyle.DEFAULT_COLOR & 0xFFFFFFFFL);
    public static final ExposedVariable COLOR_R = instance("color_r", ValueType.FLOAT, 1D);
    public static final ExposedVariable COLOR_G = instance("color_g", ValueType.FLOAT, 1D);
    public static final ExposedVariable COLOR_B = instance("color_b", ValueType.FLOAT, 1D);
    public static final ExposedVariable COLOR_A = instance("color_a", ValueType.FLOAT, 1D);
    public static final ExposedVariable WIDTH = instance("width", ValueType.FLOAT, OutlineGeometryStyle.DEFAULT_WIDTH);
    public static final ExposedVariable RAINBOW_SPEED = instance("rainbow_speed", ValueType.FLOAT, OutlineGeometryStyle.DEFAULT_SPEED);
    public static final ExposedVariable RAINBOW_SCALE = instance("rainbow_scale", ValueType.FLOAT, OutlineGeometryStyle.DEFAULT_SCALE);
    public static final ExposedVariable RAINBOW_GRADIENT = instance("rainbow_gradient", ValueType.BOOL, 0D);
    public static final ExposedVariable RAINBOW_PHASE = instance("rainbow_phase", ValueType.FLOAT, 0D);
    public static final ExposedVariable DETERMINISTIC = instance("deterministic", ValueType.BOOL, 1D);
    public static final ExposedVariable TEXTURE_MIX = instance("texture_mix", ValueType.FLOAT, OutlineGeometryStyle.DEFAULT_MIX);
    public static final ExposedVariable GLOW_R = instance("glow_r", ValueType.FLOAT, 1D);
    public static final ExposedVariable GLOW_G = instance("glow_g", ValueType.FLOAT, 1D);
    public static final ExposedVariable GLOW_B = instance("glow_b", ValueType.FLOAT, 1D);
    public static final ExposedVariable GLOW = instance("glow", ValueType.FLOAT, OutlineGeometryStyle.DEFAULT_GLOW);
    public static final ExposedVariable GLOW_RADIUS = instance("glow_radius", ValueType.FLOAT, OutlineGeometryStyle.DEFAULT_GLOW_RADIUS);
    public static final ExposedVariable ENABLED = instance("enabled", ValueType.BOOL, 1D);

    /** The four channels of the color of each side, side by side in the order of {@link OutlineFace}. */
    public static final List<ExposedVariable> FACES = faceChannels();

    public static final List<ExposedVariable> ALL = all();

    private OutlineGeometryVariables()
    {
    }

    private static ExposedVariable instance(String id, ValueType type, double defaultValue)
    {
        return ExposedVariable.instance(id, type, defaultValue, PREFIX + id, PREFIX + id + ".description");
    }

    private static List<ExposedVariable> faceChannels()
    {
        List<ExposedVariable> variables = new ArrayList<>();

        for (OutlineFace face : OutlineFace.values())
        {
            for (String channel : OutlineFace.CHANNELS)
            {
                String id = face.paramId(channel);

                variables.add(ExposedVariable.instance(id, ValueType.FLOAT, 1D, PREFIX + id, PREFIX + "face_color_" + channel + ".description"));
            }
        }

        return List.copyOf(variables);
    }

    private static List<ExposedVariable> all()
    {
        List<ExposedVariable> variables = new ArrayList<>(List.of(
            COLOR, COLOR_R, COLOR_G, COLOR_B, COLOR_A, WIDTH, RAINBOW_SPEED, RAINBOW_SCALE, RAINBOW_GRADIENT, RAINBOW_PHASE, DETERMINISTIC, TEXTURE_MIX, GLOW_R, GLOW_G, GLOW_B, GLOW, GLOW_RADIUS, ENABLED
        ));

        variables.addAll(FACES);

        return List.copyOf(variables);
    }
}
