package mchorse.bbs_mod.models.mineimator;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** Resolves a model instance's initial pose; unrelated instances never overwrite it. */
public final class MineimatorObjectState
{
    private MineimatorObjectState()
    {}

    public static String modelFile(byte[] source)
    {
        JsonObject object = parse(source);
        String resource = "";

        for (JsonElement item : MineimatorValues.array(object, "templates"))
        {
            JsonObject template = item.getAsJsonObject();
            if (template.has("model")) { resource = template.get("model").getAsString(); break; }
        }

        for (JsonElement item : MineimatorValues.array(object, "resources"))
        {
            JsonObject entry = item.getAsJsonObject();
            if (entry.has("filename") && entry.has("id") && entry.get("id").getAsString().equals(resource)) return entry.get("filename").getAsString();
        }

        return "";
    }

    public static Map<String, JsonObject> read(byte[] source)
    {
        JsonObject object = parse(source);
        Map<String, JsonObject> states = new LinkedHashMap<>();
        String instance = "";

        for (JsonElement item : MineimatorValues.array(object, "timelines"))
        {
            JsonObject timeline = item.getAsJsonObject();
            if (timeline.has("type") && timeline.get("type").getAsString().equals("model"))
            {
                instance = timeline.get("id").getAsString();
                states.put("", state(timeline));
                break;
            }
        }

        int drawOrder = 0;
        for (JsonElement item : MineimatorValues.array(object, "timelines"))
        {
            JsonObject timeline = item.getAsJsonObject();
            if (!timeline.has("model_part_name")) continue;
            if (timeline.has("part_of") && !timeline.get("part_of").getAsString().equals(instance)) continue;
            JsonObject state = state(timeline);
            state.addProperty("DRAW_ORDER",drawOrder++);
            states.put(timeline.get("model_part_name").getAsString(), state);
        }

        return states;
    }

    /** The values of a timeline at its first frame, in the axes of a model file. */
    private static JsonObject state(JsonObject timeline)
    {
        JsonObject state = timeline.has("default_values") ? timeline.getAsJsonObject("default_values").deepCopy() : new JsonObject();
        if (timeline.has("depth")) state.add("DEPTH",timeline.get("depth").deepCopy());
        if (timeline.has("lock_bend")) state.add("LOCK_BEND",timeline.get("lock_bend").deepCopy());
        if (timeline.has("inherit") && timeline.getAsJsonObject("inherit").has("scale")) state.add("INHERIT_SCALE",timeline.getAsJsonObject("inherit").get("scale").deepCopy());
        if (timeline.has("inherit") && timeline.getAsJsonObject("inherit").has("bend")) state.add("INHERIT_BEND",timeline.getAsJsonObject("inherit").get("bend").deepCopy());

        if (timeline.has("keyframes") && timeline.getAsJsonObject("keyframes").has("0"))
        {
            timeline.getAsJsonObject("keyframes").getAsJsonObject("0").entrySet().forEach(entry -> state.add(entry.getKey(), entry.getValue().deepCopy()));
        }

        MineimatorAxes.toModel(state);

        return state;
    }

    private static JsonObject parse(byte[] source)
    {
        return JsonParser.parseString(new String(source, StandardCharsets.UTF_8)).getAsJsonObject();
    }
}
