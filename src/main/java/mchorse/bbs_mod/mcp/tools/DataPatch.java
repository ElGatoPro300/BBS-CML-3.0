package mchorse.bbs_mod.mcp.tools;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.Map;

/** Changes a part of some data the way a JSON merge patch does: objects are merged, null removes a key and the rest is replaced. */
public final class DataPatch
{
    /** For the descriptions of the tools that take one */
    public static final String DESCRIPTION = "Only what changes, in the shape of the data that is read: objects are merged, null removes a key, lists are replaced";

    public static MapType apply(MapType current, JsonObject patch)
    {
        MapType result = current == null ? new MapType() : (MapType) current.copy();

        for (Map.Entry<String, JsonElement> entry : patch.entrySet())
        {
            String key = entry.getKey();
            JsonElement value = entry.getValue();

            if (value.isJsonNull())
            {
                result.remove(key);
            }
            else if (value instanceof JsonObject object)
            {
                result.put(key, apply(result.get(key) instanceof MapType map ? map : null, object));
            }
            else
            {
                BaseType previous = result.get(key);

                result.put(key, DataJson.toData(value, previous));
            }
        }

        return result;
    }

    /** @return whether the data holds what was written, which for an object can be only some of its keys */
    public static boolean isApplied(JsonElement data, JsonElement written)
    {
        if (written instanceof JsonObject object)
        {
            return isObjectApplied(data, object);
        }

        if (written instanceof JsonArray array)
        {
            if (!(data instanceof JsonArray now) || now.size() != array.size())
            {
                return false;
            }

            for (int i = 0; i < array.size(); i++)
            {
                if (!isApplied(now.get(i), array.get(i)))
                {
                    return false;
                }
            }

            return true;
        }

        if (data instanceof JsonPrimitive now && written instanceof JsonPrimitive primitive)
        {
            return toComparable(now).equals(toComparable(primitive));
        }

        return data.equals(written);
    }

    private static boolean isObjectApplied(JsonElement data, JsonObject written)
    {
        if (!(data instanceof JsonObject now))
        {
            return false;
        }

        for (Map.Entry<String, JsonElement> entry : written.entrySet())
        {
            JsonElement value = now.get(entry.getKey());

            if (entry.getValue().isJsonNull() ? value != null : value == null || !isApplied(value, entry.getValue()))
            {
                return false;
            }
        }

        return true;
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

    private DataPatch()
    {}
}
