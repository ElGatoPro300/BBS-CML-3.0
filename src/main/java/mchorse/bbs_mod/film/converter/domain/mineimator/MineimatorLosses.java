package mchorse.bbs_mod.film.converter.domain.mineimator;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** What an object of a project uses that this import does not take. */
public final class MineimatorLosses
{
    /**
     * How the values that need no word start: the switches and the details of what is already told, or taken as an approximation, and what only
     * says something with an object that is told as a whole.
     */
    private static final List<String> QUIET = List.of(
        "TRANSITION", "EASE_", "MODIFIER_SHAKE", "MODIFIER_WAVE", "MODIFIER_PHYSICS_USE_ROTATION", "MODIFIER_GLASS_", "BEND_ANGLE_LEGACY",
        "BG_TEXTURE_ANI_SPEED", "SUBSURFACE_", "LIGHT_SPECULAR_STRENGTH", "LIGHT_SHADOW_BLUR", "TEXT_AA", "PHYS_ENABLED",
        "CUSTOM_SEED", "SEED", "FORCE_", "LIQUID_", "VOLUME_"
    );
    /** The same for the ones of a camera: the details of the effects that are taken or told, and the swirl, which that program does not draw. */
    private static final List<String> KNOWN_EFFECTS = List.of(
        "CAM_ASPECT", "CAM_BLACK_LINES", "CAM_BLADE_", "CAM_BLOOM", "CAM_BRIGHTNESS", "CAM_CA", "CAM_COLOR_", "CAM_CONTRAST", "CAM_DISTORT", "CAM_DOF",
        "CAM_EXPOSURE", "CAM_GAMMA", "CAM_HEAT_", "CAM_HEIGHT", "CAM_LENS_DIRT", "CAM_LIGHT_MANAGEMENT", "CAM_OUTLINE", "CAM_PIXEL_SORT", "CAM_SIZE_",
        "CAM_SWIRL", "CAM_TONEMAPPER", "CAM_VERTEX_SNAP", "CAM_WIDTH", "CAM_CARTOONIZE"
    );

    private MineimatorLosses()
    {}

    /** What the project as a whole uses: its sky and its render settings. */
    public static Set<MineimatorFeature> find(MineimatorProject project)
    {
        Set<MineimatorFeature> found = EnumSet.noneOf(MineimatorFeature.class);

        for (MineimatorFeature feature : MineimatorFeature.values())
        {
            for (MineimatorFeature.Sign sign : feature.signs)
            {
                JsonObject options = sign.source() == '!' ? project.background() : sign.source() == '%' ? project.render() : null;

                if (options != null && isUsed(getOption(options, sign.name()), sign.neutral()))
                {
                    found.add(feature);
                }
            }
        }

        return found;
    }

    /** What an object uses. */
    public static Set<MineimatorFeature> find(MineimatorProject project, MineimatorNode node)
    {
        Set<MineimatorFeature> found = EnumSet.noneOf(MineimatorFeature.class);
        MineimatorTimeline timeline = node.timeline;
        List<JsonObject> values = getValues(timeline);
        JsonObject template = timeline.template() == null ? null : project.templates().get(timeline.template());

        for (MineimatorFeature feature : MineimatorFeature.values())
        {
            for (MineimatorFeature.Sign sign : feature.signs)
            {
                if (sign.type() != null && !timeline.is(sign.type()) || sign.needs() != null && !isOn(values, sign.needs()))
                {
                    continue;
                }

                boolean used = switch (sign.source())
                {
                    case '@' -> isUsed(getOption(timeline.data(), sign.name()), sign.neutral());
                    case '$' -> template != null && isUsed(getOption(template, sign.name()), sign.neutral());
                    case '!', '%' -> false;
                    default -> values.stream().anyMatch((map) -> isUsed(map, sign));
                };

                if (used)
                {
                    found.add(feature);
                }
            }
        }

        return found;
    }

    /** The names of the values of an object that nothing here knows: a newer program may have written them. */
    public static Set<String> findUnknown(MineimatorTimeline timeline)
    {
        Set<String> unknown = new TreeSet<>();

        for (JsonObject values : getValues(timeline))
        {
            for (String name : values.keySet())
            {
                if (MineimatorValue.of(name) == null && !isKnown(name))
                {
                    unknown.add(name);
                }
            }
        }

        return unknown;
    }

    private static boolean isKnown(String name)
    {
        for (MineimatorFeature feature : MineimatorFeature.values())
        {
            if (feature.signs.stream().anyMatch((sign) -> sign.matches(name)))
            {
                return true;
            }
        }

        return (name.startsWith("CAM_") ? KNOWN_EFFECTS : QUIET).stream().anyMatch(name::startsWith);
    }

    /** What the object says by itself and at each keyframe, as the file has it. */
    private static List<JsonObject> getValues(MineimatorTimeline timeline)
    {
        List<JsonObject> values = new ArrayList<>();

        values.add(MineimatorProjectReader.object(timeline.data(), "default_values"));

        for (JsonElement keyframe : MineimatorProjectReader.object(timeline.data(), "keyframes").asMap().values())
        {
            values.add(keyframe.getAsJsonObject());
        }

        return values;
    }

    private static boolean isOn(List<JsonObject> values, String name)
    {
        return values.stream().anyMatch((map) -> MineimatorProjectReader.flag(map, name, false));
    }

    private static boolean isUsed(JsonObject values, MineimatorFeature.Sign sign)
    {
        if (sign.neutral() != null)
        {
            return isUsed(values.get(sign.name()), sign.neutral());
        }

        return values.keySet().stream().anyMatch(sign::matches);
    }

    private static boolean isUsed(JsonElement value, String neutral)
    {
        if (value == null || !value.isJsonPrimitive())
        {
            return false;
        }

        JsonPrimitive primitive = value.getAsJsonPrimitive();

        if (primitive.isString())
        {
            return !primitive.getAsString().equalsIgnoreCase(neutral) && !primitive.getAsString().equals("null");
        }

        double number = primitive.isBoolean() ? (primitive.getAsBoolean() ? 1D : 0D) : primitive.getAsDouble();

        /* A color or a text as a number only says something when it is not the one of nothing */
        return Math.abs(number - toNumber(neutral)) > 0.0001D;
    }

    private static double toNumber(String neutral)
    {
        try
        {
            return neutral.startsWith("#") ? Integer.parseInt(neutral.substring(1), 16) : Double.parseDouble(neutral);
        }
        catch (NumberFormatException exception)
        {
            return 0D;
        }
    }

    private static JsonElement getOption(JsonObject object, String path)
    {
        int dot = path.indexOf('.');

        if (dot < 0)
        {
            return object.get(path);
        }

        return getOption(MineimatorProjectReader.object(object, path.substring(0, dot)), path.substring(dot + 1));
    }
}
