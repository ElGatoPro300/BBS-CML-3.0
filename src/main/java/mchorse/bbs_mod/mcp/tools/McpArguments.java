package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/** Reads the arguments of a call, which already follow the schema of the tool. */
public final class McpArguments
{
    public static String getString(JsonObject arguments, String name, String defaultValue)
    {
        return arguments.has(name) ? arguments.get(name).getAsString() : defaultValue;
    }

    public static int getInt(JsonObject arguments, String name, int defaultValue)
    {
        return arguments.has(name) ? arguments.get(name).getAsBigDecimal().intValue() : defaultValue;
    }

    public static float getFloat(JsonObject arguments, String name, float defaultValue)
    {
        return arguments.has(name) ? arguments.get(name).getAsFloat() : defaultValue;
    }

    public static boolean getBool(JsonObject arguments, String name, boolean defaultValue)
    {
        return arguments.has(name) ? arguments.get(name).getAsBoolean() : defaultValue;
    }

    /** @return the texts of a list, such as the segments of a path; empty when it was left out */
    public static List<String> getStrings(JsonObject arguments, String name)
    {
        List<String> strings = new ArrayList<>();

        if (arguments.has(name))
        {
            for (JsonElement element : arguments.getAsJsonArray(name))
            {
                strings.add(element.getAsString());
            }
        }

        return strings;
    }

    private McpArguments()
    {}
}
