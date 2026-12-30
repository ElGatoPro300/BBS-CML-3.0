package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Writes the arguments of a call for the person who has to accept it, with nothing in them that hides another part. */
public final class ToolCallText
{
    /** Longer texts are the content of files */
    private static final int MAX_LENGTH = 2000;

    public static List<String> describe(JsonObject arguments)
    {
        List<String> lines = new ArrayList<>();

        for (Map.Entry<String, JsonElement> entry : arguments.entrySet())
        {
            JsonElement value = entry.getValue();

            if (value instanceof JsonArray array && !array.isEmpty())
            {
                for (int i = 0; i < array.size(); i++)
                {
                    lines.add(clean(entry.getKey() + " " + (i + 1) + ": " + toText(array.get(i))));
                }
            }
            else
            {
                lines.add(clean(entry.getKey() + ": " + toText(value)));
            }
        }

        return lines;
    }

    private static String toText(JsonElement value)
    {
        return value.isJsonPrimitive() ? value.getAsString() : value.toString();
    }

    private static String clean(String text)
    {
        StringBuilder builder = new StringBuilder();
        int length = Math.min(text.length(), MAX_LENGTH);

        for (int i = 0; i < length; i++)
        {
            char character = text.charAt(i);
            int type = Character.getType(character);

            /* The codes of Minecraft for colors, and the characters that are not seen or that turn the text around */
            if (character == '\u00a7' || type == Character.CONTROL || type == Character.FORMAT || type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR)
            {
                builder.append(String.format("\\u%04x", (int) character));
            }
            else
            {
                builder.append(character);
            }
        }

        if (text.length() > length)
        {
            builder.append("... (").append(text.length()).append(')');
        }

        return builder.toString();
    }

    private ToolCallText()
    {}
}
