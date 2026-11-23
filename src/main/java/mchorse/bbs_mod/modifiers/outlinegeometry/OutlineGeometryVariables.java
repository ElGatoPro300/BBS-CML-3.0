package mchorse.bbs_mod.modifiers.outlinegeometry;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;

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
    public static final ExposedVariable GLOW = instance("glow", ValueType.FLOAT, OutlineGeometryStyle.DEFAULT_GLOW);
    public static final ExposedVariable GLOW_RADIUS = instance("glow_radius", ValueType.FLOAT, OutlineGeometryStyle.DEFAULT_GLOW_RADIUS);
    public static final ExposedVariable ENABLED = instance("enabled", ValueType.BOOL, 1D);

    /** The four channels of the color of each side, side by side in the order of {@link OutlineFace}. */
    public static final List<ExposedVariable> FACES = faceChannels();

    /** The parts of every color of the gradient (colors from 1) and the nine numbers of its transform. */
    public static final List<ExposedVariable> GRADIENT = gradient();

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

    private static List<ExposedVariable> gradient()
    {
        List<ExposedVariable> variables = new ArrayList<>();

        for (int stop = 0; stop < OutlineGradient.MAX_STOPS; stop++)
        {
            int argb = OutlineGradient.DEFAULT_COLORS[stop];
            double[] defaults = {(argb >> 16 & 255) / 255D, (argb >> 8 & 255) / 255D, (argb & 255) / 255D, 1D, OutlineGradient.DEFAULT_POSITIONS[stop]};

            for (int part = 0; part < OutlineGeometryModifier.GRADIENT_PARTS.length; part++)
            {
                String id = OutlineGeometryModifier.gradientParamId(stop, part);

                variables.add(ExposedVariable.instance(id, ValueType.FLOAT, defaults[part], PREFIX + id, PREFIX + "gradient_color_" + OutlineGeometryModifier.GRADIENT_PARTS[part] + ".description"));
            }
        }

        for (String id : OutlineGeometryModifier.GRADIENT_TRANSFORM)
        {
            variables.add(ExposedVariable.instance(id, ValueType.FLOAT, 0D, PREFIX + id, PREFIX + id + ".description"));
        }

        variables.add(ExposedVariable.instance(OutlineGeometryModifier.GRADIENT_SCALE, ValueType.FLOAT, 1D, PREFIX + OutlineGeometryModifier.GRADIENT_SCALE, PREFIX + OutlineGeometryModifier.GRADIENT_SCALE + ".description"));

        for (String id : OutlineGeometryModifier.RAINBOW_TRANSFORM)
        {
            variables.add(ExposedVariable.instance(id, ValueType.FLOAT, 0D, PREFIX + id, PREFIX + id + ".description"));
        }

        return List.copyOf(variables);
    }

    private static List<ExposedVariable> all()
    {
        List<ExposedVariable> variables = new ArrayList<>(List.of(
            COLOR, COLOR_R, COLOR_G, COLOR_B, COLOR_A, WIDTH, RAINBOW_SPEED, RAINBOW_SCALE, RAINBOW_GRADIENT, RAINBOW_PHASE, DETERMINISTIC, TEXTURE_MIX, GLOW, GLOW_RADIUS, ENABLED
        ));

        variables.addAll(FACES);
        variables.addAll(GRADIENT);

        return List.copyOf(variables);
    }
}
