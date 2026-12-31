package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Base64;

/** What a tool answers: texts and pictures, in order. */
public final class McpToolResult
{
    private final JsonArray content = new JsonArray();
    private final boolean error;

    public static McpToolResult text(String text)
    {
        return new McpToolResult(false).addText(text);
    }

    /** Data goes as compact text, which every client gives to the model */
    public static McpToolResult json(JsonElement data)
    {
        return text(data.toString());
    }

    public static McpToolResult error(String message)
    {
        return new McpToolResult(true).addText(message);
    }

    public static McpToolResult png(byte[] picture)
    {
        return new McpToolResult(false).addPng(picture);
    }

    private McpToolResult(boolean error)
    {
        this.error = error;
    }

    public boolean isError()
    {
        return this.error;
    }

    public McpToolResult addText(String text)
    {
        JsonObject item = new JsonObject();

        item.addProperty("type", "text");
        item.addProperty("text", text);
        this.content.add(item);

        return this;
    }

    public McpToolResult addPng(byte[] picture)
    {
        JsonObject item = new JsonObject();

        item.addProperty("type", "image");
        item.addProperty("data", Base64.getEncoder().encodeToString(picture));
        item.addProperty("mimeType", "image/png");
        this.content.add(item);

        return this;
    }

    public JsonObject toJson()
    {
        JsonObject result = new JsonObject();

        result.add("content", this.content);
        result.addProperty("isError", this.error);

        return result;
    }
}
