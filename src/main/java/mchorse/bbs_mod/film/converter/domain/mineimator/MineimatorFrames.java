package mchorse.bbs_mod.film.converter.domain.mineimator;

import mchorse.bbs_mod.models.mineimator.MineimatorRig;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Keyframes that were saved by themselves ({@code .miframes}): of one object, or of the parts of a model.
 *
 * @param project a project where only the object they are put on is, which moves as they say
 * @param parts the parts that have keyframes
 * @param whole whether the object itself has keyframes
 */
public record MineimatorFrames(MineimatorProject project, Set<String> parts, boolean whole)
{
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
        try
        {
            JsonObject source = JsonParser.parseString(text).getAsJsonObject();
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
            Set<String> parts = new HashSet<>(keyframes.keySet());

            parts.retainAll(rig.parts().keySet());

            return new MineimatorFrames(MineimatorProjectReader.read(root.toString(), ""), parts, keyframes.containsKey(""));
        }
        catch (JsonParseException | IllegalStateException | UnsupportedOperationException | NumberFormatException exception)
        {
            throw new IllegalArgumentException("invalid_source", exception);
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
