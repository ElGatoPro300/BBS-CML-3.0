package mchorse.bbs_mod.mcp.tools;

import mchorse.bbs_mod.api.film.FilmEdits;
import mchorse.bbs_mod.api.values.ValueTree;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.List;
import java.util.Map;

/** Makes in a film the changes that a client describes. They go in order, and each one sees what the ones before did. */
public final class FilmOperations
{
    public static final List<String> KINDS = List.of("set", "add_replay", "remove_replay", "move_replay", "add_clip", "remove_clip");

    private static final int MAX_TICK = 10000000;

    /* Schemas */

    public static JsonSchemaBuilder createOperationSchema()
    {
        return new JsonSchemaBuilder()
            .choice("op", "set writes data at a path; the others add, remove or move", KINDS)
            .optional()
            .strings("path", "set: the value. add_clip: the list of clips, [\"camera\"] or [\"replays\", \"0\", \"actions\"]. remove_clip: the clip")
            .data("data", "set: the new data, where a group keeps the keys that are left out and a list is replaced. add_replay and add_clip: properties of the new one, in the shape that film_read gives with raw")
            .integer("index", "remove_replay and move_replay: which replay", 0L, 100000L)
            .integer("to", "move_replay: its new index", 0L, 100000L)
            .string("type", "add_clip: type of the clip")
            .integer("tick", "add_clip: when it starts", 0L, MAX_TICK)
            .integer("duration", "add_clip: how many ticks it lasts", 1L, MAX_TICK)
            .integer("layer", "add_clip: its layer; the first free one when left out", 0L, 1000L);
    }

    public static JsonSchemaBuilder createChannelSchema()
    {
        return new JsonSchemaBuilder().optional()
            .integer("replay", "Index of the replay that has the channel", 0L, 100000L)
            .string("channel", "Id of the channel, as film_describe_replay lists it")
            .strings("path", "Instead of replay and channel: path of any other channel, such as one of a camera clip")
            .number("remove_from", "Remove the keyframes from this tick, before adding the new ones")
            .number("remove_to", "Last tick to remove; the end when left out")
            .objects("keyframes", "Keyframes to add; one at the same tick is changed", new JsonSchemaBuilder()
                .number("tick", "Tick of the film")
                .data("value", "Value, in the shape that the keyframe type of the channel has")
                .optional()
                .string("interpolation", "Id of bbs_catalog for the way to the next keyframe"));
    }

    /* Changes */

    /** @return what each operation made, with what a value did not accept */
    public static JsonArray apply(Film film, JsonArray operations)
    {
        JsonArray results = new JsonArray();

        for (int i = 0; i < operations.size(); i++)
        {
            try
            {
                results.add(apply(film, operations.get(i).getAsJsonObject()));
            }
            catch (IllegalArgumentException | McpToolException exception)
            {
                throw new McpToolException("Operation " + i + ": " + exception.getMessage() + ". Nothing was changed", exception);
            }
        }

        return results;
    }

    private static JsonObject apply(Film film, JsonObject operation)
    {
        JsonObject result = new JsonObject();
        String kind = operation.get("op").getAsString();

        result.addProperty("op", kind);

        switch (kind)
        {
            case "set" -> set(film, operation, result);
            case "add_replay" -> addReplay(film, operation, result);
            case "remove_replay" -> film.replays.remove(getReplay(film, getInt(operation, "index")));
            case "move_replay" ->
            {
                getReplay(film, getInt(operation, "to"));
                getReplay(film, getInt(operation, "index"));
                film.replays.move(getInt(operation, "index"), getInt(operation, "to"));
            }
            case "add_clip" -> addClip(film, operation, result);
            case "remove_clip" -> removeClip(film, McpArguments.getStrings(operation, "path"));
            default -> throw new McpToolException("Unknown operation " + kind);
        }

        return result;
    }

    /** @return how many keyframes were added and removed */
    public static JsonObject applyKeyframes(Film film, JsonArray channels)
    {
        int added = 0;
        int removed = 0;

        for (int i = 0; i < channels.size(); i++)
        {
            JsonObject entry = channels.get(i).getAsJsonObject();

            try
            {
                KeyframeChannel<?> channel = findChannel(film, entry);

                if (entry.has("remove_from"))
                {
                    removed += FilmEdits.removeKeyframes(channel, entry.get("remove_from").getAsFloat(),
                        McpArguments.getFloat(entry, "remove_to", Float.POSITIVE_INFINITY));
                }

                if (entry.has("keyframes"))
                {
                    added += insertKeyframes(channel, entry.getAsJsonArray("keyframes"));
                }
            }
            catch (IllegalArgumentException | McpToolException exception)
            {
                throw new McpToolException("Channel " + i + ": " + exception.getMessage() + ". Nothing was changed", exception);
            }
        }

        JsonObject result = new JsonObject();

        result.addProperty("added", added);
        result.addProperty("removed", removed);

        return result;
    }

    public static Replay getReplay(Film film, int index)
    {
        List<Replay> replays = film.replays.getList();

        if (index < 0 || index >= replays.size())
        {
            throw new McpToolException("There is no replay " + index + ": the film has " + replays.size());
        }

        return replays.get(index);
    }

    /* Operations */

    private static void set(Film film, JsonObject operation, JsonObject result)
    {
        List<String> path = McpArguments.getStrings(operation, "path");

        if (path.isEmpty() || !operation.has("data"))
        {
            throw new McpToolException("set needs a path and data");
        }

        /* A channel of a form that has no keyframes yet is not there until it is written */
        BaseType current = ValueTree.resolve(film, path) == null ? null : ValueTree.read(film, path);
        JsonElement written = operation.get("data");
        BaseType now = FilmEdits.set(film, path, DataJson.toData(written, current));
        JsonElement value = now == null ? null : DataJson.toJson(now);

        if (value == null || !contains(value, written))
        {
            result.addProperty("warning", "The value did not take the data as it was given");

            if (value != null && value.toString().length() < 2000)
            {
                result.add("value", value);
            }
        }
    }

    private static void addReplay(Film film, JsonObject operation, JsonObject result)
    {
        Replay replay = film.replays.addReplay();

        if (operation.has("data"))
        {
            replay.fromData(toMap(operation.get("data"), replay.toData()));
        }

        result.addProperty("index", film.replays.getList().size() - 1);
    }

    private static void addClip(Film film, JsonObject operation, JsonObject result)
    {
        List<String> path = McpArguments.getStrings(operation, "path");

        if (!operation.has("type") || !(ValueTree.resolve(film, path) instanceof Clips clips))
        {
            throw new McpToolException("add_clip needs a type and the path of a list of clips");
        }

        String type = operation.get("type").getAsString();
        /* A clip with its defaults says which types its numbers have */
        BaseType defaults = operation.has("data") ? FilmEdits.addClip(new Clips("", clips.getFactory()), type, 0, 1, 0, null).toData() : null;
        MapType data = operation.has("data") ? toMap(operation.get("data"), defaults) : null;
        Clip clip = FilmEdits.addClip(clips, type, getInt(operation, "tick"), getInt(operation, "duration"),
            McpArguments.getInt(operation, "layer", -1), data);

        result.addProperty("index", clips.getIndex(clip));
        result.addProperty("layer", clip.layer.get());
    }

    private static void removeClip(Film film, List<String> path)
    {
        if (path.isEmpty() || !(ValueTree.resolve(film, path) instanceof Clip clip)
            || !(ValueTree.resolve(film, path.subList(0, path.size() - 1)) instanceof Clips clips))
        {
            throw new McpToolException("There is no clip at " + path);
        }

        clips.remove(clip);
    }

    /* Keyframes */

    private static KeyframeChannel<?> findChannel(Film film, JsonObject entry)
    {
        if (entry.has("path"))
        {
            BaseValue value = ValueTree.resolve(film, McpArguments.getStrings(entry, "path"));

            if (value instanceof KeyframeChannel<?> channel)
            {
                return channel;
            }

            throw new McpToolException("There is no channel at " + McpArguments.getStrings(entry, "path"));
        }

        if (!entry.has("channel"))
        {
            throw new McpToolException("replay and channel, or path, are required");
        }

        return FilmEdits.getChannel(getReplay(film, getInt(entry, "replay")), entry.get("channel").getAsString());
    }

    private static <T> int insertKeyframes(KeyframeChannel<T> channel, JsonArray keyframes)
    {
        T empty = channel.getFactory().createEmpty();
        BaseType sample = empty == null ? null : channel.getFactory().toData(empty);

        for (JsonElement element : keyframes)
        {
            JsonObject keyframe = element.getAsJsonObject();
            BaseType value = DataJson.toData(keyframe.get("value"), sample);

            if (sample != null && value.getClass() != sample.getClass() && !(value.isNumeric() && sample.isNumeric()))
            {
                throw new McpToolException("The value has another shape. One of this channel is like " + DataJson.toJson(sample));
            }

            FilmEdits.insertKeyframe(channel, keyframe.get("tick").getAsFloat(), value, McpArguments.getString(keyframe, "interpolation", null));
        }

        return keyframes.size();
    }

    /* Data */

    private static MapType toMap(JsonElement data, BaseType current)
    {
        if (DataJson.toData(data, current) instanceof MapType map)
        {
            return map;
        }

        throw new McpToolException("data has to be an object");
    }

    private static int getInt(JsonObject operation, String name)
    {
        if (!operation.has(name))
        {
            throw new McpToolException(name + " is required");
        }

        return McpArguments.getInt(operation, name, 0);
    }

    /** @return whether a value is what was written, which for a group can be only some of its keys */
    private static boolean contains(JsonElement value, JsonElement written)
    {
        if (written instanceof JsonObject object)
        {
            for (Map.Entry<String, JsonElement> entry : object.entrySet())
            {
                if (!(value instanceof JsonObject now) || !now.has(entry.getKey()) || !contains(now.get(entry.getKey()), entry.getValue()))
                {
                    return false;
                }
            }

            return true;
        }

        if (written instanceof JsonArray array)
        {
            if (!(value instanceof JsonArray now) || now.size() != array.size())
            {
                return false;
            }

            for (int i = 0; i < array.size(); i++)
            {
                if (!contains(now.get(i), array.get(i)))
                {
                    return false;
                }
            }

            return true;
        }

        if (value instanceof JsonPrimitive a && written instanceof JsonPrimitive b)
        {
            return toComparable(a).equals(toComparable(b));
        }

        return value.equals(written);
    }

    /** Numbers as the least precise type that keeps them, and booleans as the numbers they are saved as */
    private static Object toComparable(JsonPrimitive primitive)
    {
        if (primitive.isBoolean())
        {
            return primitive.getAsBoolean() ? 1F : 0F;
        }

        return primitive.isNumber() ? (Object) primitive.getAsFloat() : primitive.getAsString();
    }

    private FilmOperations()
    {}
}
