package mchorse.bbs_mod.film.converter.domain.mineimator;

import mchorse.bbs_mod.cubic.bend.BoneBend;
import mchorse.bbs_mod.models.mineimator.MineimatorAxes;
import mchorse.bbs_mod.models.mineimator.MineimatorRig;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Keyframes that were saved by themselves ({@code .miframes}): of one object, or of the parts of a model.
 *
 * @param project a project where only the object they are put on is, which moves as they say
 * @param starts the parts that have keyframes, with the tick of the first one; {@code ""} is the object itself
 * @param length how long they last, in ticks
 */
public record MineimatorFrames(MineimatorProject project, Map<String, Float> starts, float length)
{
    /** The first format that is written as the one of today, and the first one with an angle for each axis of a bend. */
    private static final int FIRST_FORMAT = 24;
    private static final int BEND_FORMAT = 27;
    private static final String BEND = "BEND_ANGLE";
    private static final List<String> BENDS = List.of("BEND_ANGLE_X", "BEND_ANGLE_Y", "BEND_ANGLE_Z");

    private static final String OBJECT = "object";
    private static final String PART = "part:";
    private static final String TEMPLATE = "model";
    private static final String RESOURCE = "file";

    /**
     * @param rig the parts of the model they are put on
     * @param file the name of the file of the model, or {@code null} for a person
     * @param slim whether the person has thin arms
     * @param part what the keyframes of only one object are put on: a part, or {@code ""} for the whole model
     * @throws IllegalArgumentException with {@code invalid_source} or {@link MineimatorProjectReader#UNSUPPORTED}
     */
    public static MineimatorFrames read(String text, MineimatorRig rig, String file, boolean slim, String part)
    {
        return read(text, rig, file, slim, part, false);
    }

    /**
     * Reads a walk or a run of the ones that come with Mine-imator. Many of them are in older formats, and they only have
     * what is still the same but for the name of the bend.
     */
    public static MineimatorFrames readCycle(String text, MineimatorRig rig, String file, boolean slim)
    {
        return read(text, rig, file, slim, "", true);
    }

    /** The parts that have keyframes, without the object itself. */
    public Set<String> getParts()
    {
        Set<String> parts = new HashSet<>(this.starts.keySet());

        parts.remove("");

        return parts;
    }

    /** How the last keyframe of each part ({@code ""} is the object itself) goes to what comes after it. */
    public Map<String, MineimatorEasing> getEnds()
    {
        Map<String, MineimatorEasing> ends = new HashMap<>();

        for (MineimatorTimeline timeline : this.project.timelines())
        {
            String part = timeline.id().equals(OBJECT) ? "" : timeline.part();

            if (this.starts.containsKey(part))
            {
                ends.put(part, timeline.keyframes().get(timeline.keyframes().size() - 1).easing());
            }
        }

        return ends;
    }

    private static MineimatorFrames read(String text, MineimatorRig rig, String file, boolean slim, String part, boolean cycle)
    {
        try
        {
            JsonObject source = JsonParser.parseString(text).getAsJsonObject();

            if (cycle)
            {
                update(source, rig);
            }

            JsonArray list = MineimatorProjectReader.array(source, "keyframes");

            if (!source.has("is_model") || list.isEmpty())
            {
                throw new IllegalArgumentException("invalid_source");
            }

            boolean model = MineimatorProjectReader.flag(source, "is_model", false);
            Map<String, JsonObject> keyframes = new LinkedHashMap<>();

            for (JsonElement element : list)
            {
                JsonObject keyframe = element.getAsJsonObject();
                String name = model ? MineimatorProjectReader.string(keyframe, "part_name", "") : part;
                String position = String.valueOf(MineimatorProjectReader.number(keyframe, "position", 0D));

                keyframes.computeIfAbsent(name, (key) -> new JsonObject()).add(position, MineimatorProjectReader.object(keyframe, "values"));
            }

            JsonObject root = createProject(source, rig, file, slim, keyframes);
            MineimatorProject project = MineimatorProjectReader.read(root.toString(), "");
            double length = MineimatorProjectReader.number(source, "length", project.getLastFrame());

            Map<String, Float> starts = new LinkedHashMap<>();

            keyframes.forEach((name, own) ->
            {
                if (name.isEmpty() || rig.parts().containsKey(name))
                {
                    starts.put(name, project.toTick(own.keySet().stream().mapToDouble(Double::parseDouble).min().orElse(0D)));
                }
            });

            return new MineimatorFrames(project, starts, project.toTick(length));
        }
        catch (JsonParseException | IllegalStateException | UnsupportedOperationException | NumberFormatException exception)
        {
            throw new IllegalArgumentException("invalid_source", exception);
        }
    }

    /** Makes a file of the format of today out of one of an older one. */
    private static void update(JsonObject source, MineimatorRig rig)
    {
        int format = (int) MineimatorProjectReader.number(source, "format", 0D);

        if (format < FIRST_FORMAT || format > MineimatorProjectReader.FORMAT)
        {
            throw new IllegalArgumentException(MineimatorProjectReader.UNSUPPORTED);
        }

        source.addProperty("format", MineimatorProjectReader.FORMAT);

        for (JsonElement element : MineimatorProjectReader.array(source, "keyframes"))
        {
            JsonObject keyframe = element.getAsJsonObject();
            MineimatorRig.Part part = rig.parts().get(MineimatorProjectReader.string(keyframe, "part_name", ""));
            JsonObject values = MineimatorProjectReader.object(keyframe, "values");

            if (format < BEND_FORMAT && values.has(BEND) && part != null && part.bend() != null)
            {
                /* A part could only bend along one axis */
                for (int i = 0; i < BENDS.size(); i++)
                {
                    if (part.bend().isEnabled(MineimatorAxes.toModel(i)))
                    {
                        values.add(BENDS.get(i), values.get(BEND));

                        break;
                    }
                }
            }
        }
    }

    private static JsonObject createProject(JsonObject source, MineimatorRig rig, String file, boolean slim, Map<String, JsonObject> keyframes)
    {
        JsonObject root = new JsonObject();
        JsonObject project = new JsonObject();
        JsonArray timelines = new JsonArray();
        JsonArray resources = new JsonArray();
        JsonArray templates = new JsonArray();

        project.addProperty("tempo", MineimatorProjectReader.number(source, "tempo", 0D));
        timelines.add(createTimeline(OBJECT, file == null ? "char" : "model", "root", keyframes.get("")));

        for (MineimatorRig.Part part : rig.parts().values())
        {
            JsonObject timeline = createTimeline(PART + part.name(), "bodypart", part.parent() == null ? OBJECT : PART + part.parent(), keyframes.get(part.name()));

            timeline.addProperty("part_of", OBJECT);
            timeline.addProperty("model_part_name", part.name());
            addBend(timeline, part.bend());
            timelines.add(timeline);
        }

        if (file != null)
        {
            JsonObject resource = new JsonObject();

            resource.addProperty("id", RESOURCE);
            resource.addProperty("type", "model");
            resource.addProperty("filename", file);
            resources.add(resource);
        }

        templates.add(createTemplate(file, slim));
        root.add("format", source.get("format"));
        root.add("project", project);
        root.add("templates", templates);
        root.add("resources", resources);
        root.add("timelines", timelines);

        return root;
    }

    /** A part is bent at rest, and takes the bend of the one above it, as its model says. */
    private static void addBend(JsonObject timeline, BoneBend bend)
    {
        if (bend == null)
        {
            return;
        }

        JsonObject inherit = new JsonObject();
        JsonObject defaults = new JsonObject();

        for (int i = 0; i < BENDS.size(); i++)
        {
            int component = MineimatorAxes.toModel(i);

            if (bend.isEnabled(component))
            {
                defaults.addProperty(BENDS.get(i), bend.rest.get(component));
            }
        }

        inherit.addProperty("bend", bend.inherit);
        timeline.add("inherit", inherit);
        timeline.add("default_values", defaults);
    }

    private static JsonObject createTemplate(String file, boolean slim)
    {
        JsonObject template = new JsonObject();

        template.addProperty("id", TEMPLATE);

        if (file != null)
        {
            template.addProperty("type", "model");
            template.addProperty("model", RESOURCE);

            return template;
        }

        JsonObject model = new JsonObject();
        JsonObject state = new JsonObject();

        state.addProperty("type", slim ? "slim" : "default");
        model.addProperty("name", MineimatorHumans.NAME);
        model.add("state", state);
        template.addProperty("type", "char");
        template.add("model", model);

        return template;
    }

    private static JsonObject createTimeline(String id, String type, String parent, JsonObject keyframes)
    {
        JsonObject timeline = new JsonObject();

        timeline.addProperty("id", id);
        timeline.addProperty("type", type);
        timeline.addProperty("temp", TEMPLATE);
        timeline.addProperty("parent", parent);
        timeline.addProperty("scale_resize", id.equals(OBJECT));
        timeline.add("keyframes", keyframes == null ? new JsonObject() : keyframes);

        return timeline;
    }
}
