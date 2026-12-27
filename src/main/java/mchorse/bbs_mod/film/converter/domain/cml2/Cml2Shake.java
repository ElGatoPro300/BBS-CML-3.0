package mchorse.bbs_mod.film.converter.domain.cml2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.film.converter.domain.fs.FsModifiers;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The shake of a form: sines and cosines added to its transform. The Shake modifier of 3.0 is noise, so this one becomes two Math
 * modifiers with the same formulas, one that moves and one that turns.
 */
public final class Cml2Shake
{
    public static final String FIELD = "shake";
    /** The values and the tracks of the shake, which the older films kept apart. */
    public static final List<String> FIELDS = List.of(FIELD, "shake_amount", "shake_active");

    private static final String MODERN = "shake_settings";
    private static final int YAW_PITCH = 0b0011000;
    private static final int AXES = 0b0111111;
    private static final String PERIOD = "shake_period";
    private static final String AMOUNT = "shake_amount";
    private static final String RADIANS = "0.0174532925";
    private static final String ANGLE = "var.tick / (var.shake_period + (var.shake_period == 0))";
    private static final String SIN = "sin(" + ANGLE + ")";
    private static final String COS = "cos(" + ANGLE + ")";

    /** Converts the shake of a form that is still or that no track animates. */
    public static void form(MapType form, String place, FsModifiers modifiers)
    {
        MapType settings = settings(form);

        FIELDS.forEach(form::remove);

        if (amount(settings) != 0F)
        {
            Cml2Variables variables = new Cml2Variables(place, FIELD, modifiers);

            variables.set(PERIOD, settings.getFloat(FIELD));
            variables.set(AMOUNT, amount(settings));
            formulas(place, modifiers).forEach((modifier, turns) -> modifiers.get(place, "math", modifier).putString("formula", formula(active(settings), turns)));
        }
    }

    /**
     * Converts the tracks of the shake of a form.
     *
     * @param prefix what the tracks of the form start with
     */
    public static void tracks(MapType properties, String prefix, String place, FsModifiers modifiers, MapType keyed, MigrationContext context)
    {
        MapType channel = channel(properties, prefix);

        FIELDS.forEach((field) -> properties.remove(prefix + field));

        if (channel.getList("keyframes").isEmpty())
        {
            return;
        }

        if (modifiers == null)
        {
            context.issue("unsupported_type", "track." + prefix + FIELD);

            return;
        }

        Cml2Variables variables = new Cml2Variables(place, FIELD, modifiers);

        variables.key(keyed, PERIOD, channel, (settings) -> settings.getFloat(FIELD), context);
        variables.key(keyed, AMOUNT, channel, Cml2Shake::amount, context);

        for (Map.Entry<String, Boolean> entry : formulas(place, modifiers).entrySet())
        {
            MapType formula = FsChannels.create("formula");

            for (BaseType data : channel.getList("keyframes"))
            {
                if (data instanceof MapType key)
                {
                    FsChannels.hold(formula, key.getFloat("tick"), new StringType(formula(active(key.getMap("value")), entry.getValue())));
                }
            }

            keyed.put(ModifierKeyframePaths.path(modifiers.get(place, "math", entry.getKey()).getString("instance_id"), "formula"), formula);
        }
    }

    /** The two modifiers and whether each one turns. */
    private static Map<String, Boolean> formulas(String place, FsModifiers modifiers)
    {
        Cml2Variables.math(place, "shake_move", "translate", modifiers);
        Cml2Variables.math(place, "shake_turn", "rotate", modifiers);

        return new TreeMap<>(Map.of("shake_move", false, "shake_turn", true));
    }

    private static String formula(int active, boolean turns)
    {
        String amount = " * " + Cml2Variables.read(AMOUNT);
        int axes = active & AXES;

        if (!turns)
        {
            return axis(axes, 0, SIN + amount) + ", " + axis(axes, 1, "-1 * " + SIN + amount) + ", " + axis(axes, 2, COS + amount);
        }

        amount += " * " + RADIANS;

        /* Only turning to the sides and up and down was a softer swing */
        if (axes == YAW_PITCH)
        {
            String swing = "pow(" + SIN + ", 2) * " + COS;

            return swing + amount + ", " + swing + " * cos(" + ANGLE + " / 2)" + amount + ", 0";
        }

        return axis(axes, 4, COS + amount) + ", " + axis(axes, 3, SIN + amount) + ", " + axis(axes, 5, SIN + amount);
    }

    private static String axis(int active, int bit, String formula)
    {
        return (active >> bit & 1) == 1 ? formula : "0";
    }

    private static float amount(MapType settings)
    {
        return settings.has("shake_amount") ? settings.getFloat("shake_amount") : settings.getFloat("shakeAmount");
    }

    private static int active(MapType settings)
    {
        return settings.has("active") ? settings.getInt("active") : settings.getInt("shake_active", YAW_PITCH);
    }

    private static MapType settings(MapType form)
    {
        if (form.get(FIELD) instanceof MapType map)
        {
            return map;
        }

        return settings(form.getFloat(FIELD), form.getFloat("shake_amount"), form.getInt("shake_active", YAW_PITCH));
    }

    private static MapType settings(float shake, float amount, int active)
    {
        MapType settings = new MapType();

        settings.putFloat(FIELD, shake);
        settings.putFloat("shake_amount", amount);
        settings.putInt("active", active);

        return settings;
    }

    /** One track of settings, joining the older ones by all of their keyframes as CML 2 did. */
    private static MapType channel(MapType properties, String prefix)
    {
        if (properties.getMap(prefix + FIELD).getString("type").equals(MODERN) || properties.getMap(prefix + FIELD).getString("type").equals(FIELD))
        {
            return properties.getMap(prefix + FIELD);
        }

        List<KeyframeChannel<Double>> channels = FIELDS.stream().map((field) -> FsChannels.numbers(numeric(properties.getMap(prefix + field)))).toList();
        Set<Float> ticks = new TreeSet<>();
        MapType result = FsChannels.create(MODERN);

        for (KeyframeChannel<Double> channel : channels)
        {
            channel.getKeyframes().forEach((key) -> ticks.add(key.getTick()));
        }

        for (float tick : ticks)
        {
            MapType key = new MapType();

            key.putFloat("tick", tick);
            key.put("value", settings(channels.get(0).interpolate(tick, 0D).floatValue(), channels.get(1).interpolate(tick, 0D).floatValue(),
                channels.get(2).interpolate(tick, (double) YAW_PITCH).intValue()));
            result.getList("keyframes").add(key);
        }

        return result;
    }

    private static MapType numeric(MapType channel)
    {
        MapType result = channel.copy().asMap();

        result.putString("type", "double");

        return result;
    }

    private Cml2Shake()
    {}
}
