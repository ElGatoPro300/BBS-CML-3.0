package mchorse.bbs_mod.film.converter.domain.mineimator;

import org.joml.Vector3d;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads a project file ({@code .miproject}). */
public final class MineimatorProjectReader
{
    /** The format of Mine-imator Community Build, the only one with the values this import knows. */
    public static final int FORMAT = 35;
    /** The message of the exception for a project of another format. */
    public static final String UNSUPPORTED = "unsupported_format";

    /** What a spawner has its settings under, and the id of the template of one that was saved by itself. */
    public static final String PARTICLES = "particles";

    private static final List<String> OFF_BY_DEFAULT = List.of("bend", "pose");
    private static final List<String> INHERIT = List.of("position", "rotation", "rot_point", "scale", "alpha", "color", "visibility", "bend", "texture", "glow_color", "pose");

    private MineimatorProjectReader()
    {}

    /** @throws IllegalArgumentException with {@code invalid_source} or {@link #UNSUPPORTED} */
    public static MineimatorProject read(String text, String fallbackName)
    {
        try
        {
            JsonObject root = JsonParser.parseString(text).getAsJsonObject();
            int format = (int) number(root, "format", 0D);

            if (!root.has("project") || !root.has("timelines"))
            {
                throw new IllegalArgumentException("invalid_source");
            }

            if (format != FORMAT)
            {
                throw new IllegalArgumentException(UNSUPPORTED);
            }

            JsonObject project = object(root, "project");
            JsonObject render = object(root, "render");
            List<MineimatorTimeline> timelines = new ArrayList<>();

            for (JsonElement element : array(root, "timelines"))
            {
                timelines.add(timeline(element.getAsJsonObject(), object(root, "background")));
            }

            List<MineimatorProject.Marker> markers = new ArrayList<>();

            for (JsonElement element : array(root, "markers"))
            {
                JsonObject marker = element.getAsJsonObject();

                markers.add(new MineimatorProject.Marker(number(marker, "position", 0D), string(marker, "name", ""), (int) number(marker, "color", 0D)));
            }

            String name = string(project, "name", "");
            double tempo = number(project, "tempo", 24D);

            /* With a preset of the program, what the file says of the light is not used, and no preset changes it */
            if (!string(project, "render_settings", "").isEmpty())
            {
                List.of("exposure", "gamma", "tonemapper").forEach(render::remove);
            }

            return new MineimatorProject(
                name.isBlank() ? fallbackName : name,
                tempo > 0D ? tempo : 24D,
                render, string(render, "bend_style", "").equals("realistic"),
                object(root, "background"), byId(root, "templates"), byId(root, "resources"), List.copyOf(timelines),
                markers
            );
        }
        catch (JsonParseException | IllegalStateException | UnsupportedOperationException | NumberFormatException e)
        {
            throw new IllegalArgumentException("invalid_source", e);
        }
    }

    /**
     * Reads a spawner that was saved by itself ({@code .miparticles}).
     *
     * @return a project with nothing but its templates: {@link #PARTICLES} is the one of the spawner
     * @throws IllegalArgumentException with {@code invalid_source} or {@link #UNSUPPORTED}
     */
    public static MineimatorProject readParticles(String text)
    {
        try
        {
            JsonObject root = JsonParser.parseString(text).getAsJsonObject();

            if (array(object(root, PARTICLES), MineimatorParticles.KINDS).isEmpty())
            {
                throw new IllegalArgumentException("invalid_source");
            }

            if ((int) number(root, "format", 0D) != FORMAT)
            {
                throw new IllegalArgumentException(UNSUPPORTED);
            }

            Map<String, JsonObject> templates = byId(root, "templates");

            templates.put(PARTICLES, root);

            return new MineimatorProject("", 24D, new JsonObject(), false, new JsonObject(), templates, byId(root, "resources"), List.of(), List.of());
        }
        catch (JsonParseException | IllegalStateException | UnsupportedOperationException | NumberFormatException e)
        {
            throw new IllegalArgumentException("invalid_source", e);
        }
    }

    private static Map<String, JsonObject> byId(JsonObject root, String key)
    {
        Map<String, JsonObject> objects = new LinkedHashMap<>();

        for (JsonElement element : array(root, key))
        {
            JsonObject object = element.getAsJsonObject();

            objects.put(string(object, "id", ""), object);
        }

        return objects;
    }

    /** @param background what an object that changes the sky starts from */
    private static MineimatorTimeline timeline(JsonObject data, JsonObject background)
    {
        JsonObject inherit = object(data, "inherit");
        Set<String> off = new HashSet<>();

        for (String key : INHERIT)
        {
            if (!flag(inherit, key, !OFF_BY_DEFAULT.contains(key)))
            {
                off.add(key);
            }
        }

        Map<MineimatorValue, Object> defaults = values(object(data, "default_values"));

        readSky(background).forEach(defaults::putIfAbsent);

        List<MineimatorKeyframe> keyframes = new ArrayList<>();

        for (Map.Entry<String, JsonElement> entry : object(data, "keyframes").entrySet())
        {
            JsonObject values = entry.getValue().getAsJsonObject();

            keyframes.add(new MineimatorKeyframe(Double.parseDouble(entry.getKey().trim()), values(values), easing(values, object(data, "default_values"))));
        }

        keyframes.sort(Comparator.comparingDouble(MineimatorKeyframe::frame));

        JsonArray pivot = array(data, "rot_point");
        String part = reference(data, "part_of");
        String template = reference(data, "temp");
        boolean ownPivot = pivot.size() >= 3 && (part != null || template == null || flag(data, "rot_point_custom", false));
        String parent = reference(data, "parent");

        return new MineimatorTimeline(
            data, string(data, "id", ""), string(data, "type", ""), string(data, "name", ""), template,
            "root".equals(parent) ? null : parent, (int) number(data, "parent_tree_index", 0D), part, string(data, "model_part_name", ""),
            Set.copyOf(off), flag(data, "scale_resize", false), flag(data, "lock_bend", true), flag(data, "hide", false),
            /* Saved as X, height, depth */
            ownPivot ? new Vector3d(pivot.get(0).getAsDouble(), pivot.get(2).getAsDouble(), pivot.get(1).getAsDouble()) : null,
            defaults, List.copyOf(keyframes)
        );
    }

    /** What the values of the sky are when no object changes them. */
    static Map<MineimatorValue, Object> readSky(JsonObject background)
    {
        Map<MineimatorValue, Object> values = new EnumMap<>(MineimatorValue.class);

        for (MineimatorValue value : MineimatorValue.values())
        {
            JsonElement element = value.option == null ? null : background.get(value.option);
            Object read = element == null || !element.isJsonPrimitive() ? null : value(value, element);

            if (read != null)
            {
                values.put(value, read);
            }
        }

        return values;
    }

    private static Map<MineimatorValue, Object> values(JsonObject data)
    {
        Map<MineimatorValue, Object> values = new EnumMap<>(MineimatorValue.class);

        for (Map.Entry<String, JsonElement> entry : data.entrySet())
        {
            MineimatorValue value = MineimatorValue.of(entry.getKey());
            Object read = value == null || !entry.getValue().isJsonPrimitive() ? null : value(value, entry.getValue());

            if (read != null)
            {
                values.put(value, read);
            }
        }

        return values;
    }

    /** A text ({@code ""} for an object that is not set) or a number. */
    private static Object value(MineimatorValue value, JsonElement element)
    {
        boolean text = element.getAsJsonPrimitive().isString();

        if (value.kind == MineimatorValue.Kind.TEXT)
        {
            return text && !element.getAsString().equals("null") ? element.getAsString() : "";
        }

        if (value.kind == MineimatorValue.Kind.COLOR && text)
        {
            return (double) Integer.parseInt(element.getAsString().replace("#", ""), 16);
        }

        return text ? null : (Object) toNumber(element);
    }

    private static MineimatorEasing easing(JsonObject values, JsonObject defaults)
    {
        String name = string(values, "TRANSITION", string(defaults, "TRANSITION", "linear"));
        float[] points = {
            (float) number(values, "EASE_IN_X", number(defaults, "EASE_IN_X", 1D)), (float) number(values, "EASE_IN_Y", number(defaults, "EASE_IN_Y", 0D)),
            (float) number(values, "EASE_OUT_X", number(defaults, "EASE_OUT_X", 0D)), (float) number(values, "EASE_OUT_Y", number(defaults, "EASE_OUT_Y", 1D))
        };

        return MineimatorEasing.of(name, points);
    }

    public static JsonObject object(JsonObject object, String key)
    {
        return object.has(key) && object.get(key).isJsonObject() ? object.getAsJsonObject(key) : new JsonObject();
    }

    public static JsonArray array(JsonObject object, String key)
    {
        return object.has(key) && object.get(key).isJsonArray() ? object.getAsJsonArray(key) : new JsonArray();
    }

    public static String string(JsonObject object, String key, String fallback)
    {
        return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsString() : fallback;
    }

    /** The id of another object, or {@code null}: the file writes "null" for none. */
    static String reference(JsonObject object, String key)
    {
        String id = string(object, key, "null");

        return id.isEmpty() || id.equals("null") ? null : id;
    }

    public static double number(JsonObject object, String key, double fallback)
    {
        return object.has(key) && object.get(key).isJsonPrimitive() && !object.getAsJsonPrimitive(key).isString() ? toNumber(object.get(key)) : fallback;
    }

    /** Files write a flag as a boolean or as a number. */
    public static boolean flag(JsonObject object, String key, boolean fallback)
    {
        return number(object, key, fallback ? 1D : 0D) > 0D;
    }

    private static double toNumber(JsonElement element)
    {
        return element.getAsJsonPrimitive().isBoolean() ? (element.getAsBoolean() ? 1D : 0D) : element.getAsDouble();
    }
}
