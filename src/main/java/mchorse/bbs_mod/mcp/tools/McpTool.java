package mchorse.bbs_mod.mcp.tools;

import com.google.gson.JsonObject;

import java.util.Objects;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * One thing that a client can ask for.
 *
 * @param description what the model reads to choose the tool: in English, it is not text of the interface
 * @param schema the arguments, made with {@link JsonSchemaBuilder}
 * @param confirmation which calls the user has to accept in the game: the ones that cannot be undone
 */
public record McpTool(String name, String description, McpPermission permission, JsonObject schema,
    Predicate<JsonObject> confirmation, Handler handler)
{
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_.-]{1,64}");

    public McpTool
    {
        Objects.requireNonNull(description);
        Objects.requireNonNull(permission);
        Objects.requireNonNull(schema);
        Objects.requireNonNull(confirmation);
        Objects.requireNonNull(handler);

        if (!NAME.matcher(name).matches())
        {
            throw new IllegalArgumentException("Not a name of a tool: " + name);
        }
    }

    /** A tool that never asks the user */
    public McpTool(String name, String description, McpPermission permission, JsonObject schema, Handler handler)
    {
        this(name, description, permission, schema, (arguments) -> false, handler);
    }

    /** @return the tool as the protocol lists it */
    public JsonObject describe()
    {
        JsonObject annotations = new JsonObject();
        JsonObject tool = new JsonObject();

        annotations.addProperty("readOnlyHint", this.permission == McpPermission.READ);
        annotations.addProperty("destructiveHint", this.permission == McpPermission.FILES || this.permission == McpPermission.WORLD);
        annotations.addProperty("openWorldHint", false);

        tool.addProperty("name", this.name);
        tool.addProperty("description", this.description);
        tool.add("inputSchema", this.schema);
        tool.add("annotations", annotations);

        return tool;
    }

    @FunctionalInterface
    public interface Handler
    {
        /**
         * Runs on a thread of the server, never on the one of the game. The arguments already follow the schema.
         *
         * @throws McpToolException with what the model has to know to try again
         */
        McpToolResult call(JsonObject arguments) throws Exception;
    }
}
