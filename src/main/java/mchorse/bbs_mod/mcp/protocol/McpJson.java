package mchorse.bbs_mod.mcp.protocol;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.List;

/** The JSON-RPC messages that the server writes. */
final class McpJson
{
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().serializeNulls().create();

    static String result(JsonPrimitive id, JsonObject result)
    {
        JsonObject message = createMessage(id);

        message.add("result", result);

        return GSON.toJson(message);
    }

    static String error(JsonPrimitive id, McpProtocolException exception)
    {
        JsonObject error = new JsonObject();

        error.addProperty("code", exception.code);
        error.addProperty("message", exception.getMessage());

        if (exception.data != null)
        {
            error.add("data", exception.data);
        }

        JsonObject message = createMessage(id);

        message.add("error", error);

        return GSON.toJson(message);
    }

    @SafeVarargs
    static JsonArray strings(List<String>... lists)
    {
        JsonArray array = new JsonArray();

        for (List<String> list : lists)
        {
            list.forEach(array::add);
        }

        return array;
    }

    private static JsonObject createMessage(JsonElement id)
    {
        JsonObject message = new JsonObject();

        message.addProperty("jsonrpc", "2.0");

        if (id != null)
        {
            message.add("id", id);
        }

        return message;
    }

    private McpJson()
    {}
}
