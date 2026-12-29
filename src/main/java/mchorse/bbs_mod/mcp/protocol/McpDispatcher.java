package mchorse.bbs_mod.mcp.protocol;

import mchorse.bbs_mod.mcp.tools.McpToolResult;
import mchorse.bbs_mod.mcp.tools.McpToolRunner;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Answers the messages of the protocol: every request in, one JSON answer out. It keeps nothing between requests, so
 * any number of threads can use it, and who may call it was decided before by the request guard.
 */
public final class McpDispatcher
{
    private static final Logger LOGGER = LoggerFactory.getLogger(McpDispatcher.class);

    /** For how long a client may keep the list of tools, which changes with the permissions of the user */
    private static final int CACHE_MS = 60000;

    private final McpServerInfo info;
    private final McpToolRunner tools;

    public McpDispatcher(McpServerInfo info, McpToolRunner tools)
    {
        this.info = info;
        this.tools = tools;
    }

    public McpResponse handle(McpRequest request)
    {
        JsonObject message = null;

        try
        {
            message = McpCall.parseEnvelope(request.body());

            McpCall call = McpCall.read(request, message);

            if (call.id() == null)
            {
                return McpResponse.empty(202);
            }

            JsonObject result = call.modern() ? this.answerModern(call) : this.answerLegacy(call);

            return McpResponse.json(200, McpJson.result(call.id(), result));
        }
        catch (McpProtocolException exception)
        {
            return McpResponse.json(exception.status, McpJson.error(message == null ? null : McpCall.readId(message), exception));
        }
        catch (RuntimeException exception)
        {
            LOGGER.error("The MCP server could not answer a request", exception);

            McpProtocolException failure = new McpProtocolException(500, McpProtocolException.INTERNAL_ERROR, "Internal error");

            return McpResponse.json(failure.status, McpJson.error(message == null ? null : McpCall.readId(message), failure));
        }
    }

    private JsonObject answerModern(McpCall call) throws McpProtocolException
    {
        JsonObject result = switch (call.method())
        {
            case "server/discover" -> this.discover();
            case "tools/list" -> cacheable(this.listTools(call));
            case "tools/call" -> this.callTool(call);
            default -> throw new McpProtocolException(404, McpProtocolException.METHOD_NOT_FOUND, "Method not found: " + call.method());
        };
        JsonObject meta = new JsonObject();

        meta.add("io.modelcontextprotocol/serverInfo", this.describeServer());
        result.addProperty("resultType", "complete");
        result.add("_meta", meta);

        return result;
    }

    private JsonObject answerLegacy(McpCall call) throws McpProtocolException
    {
        return switch (call.method())
        {
            case "initialize" -> this.initialize(call);
            case "ping" -> new JsonObject();
            case "tools/list" -> this.listTools(call);
            case "tools/call" -> this.callTool(call);
            /* Not a 404: these clients take it for a session that ended */
            default -> throw new McpProtocolException(200, McpProtocolException.METHOD_NOT_FOUND, "Method not found: " + call.method());
        };
    }

    private JsonObject discover()
    {
        JsonObject result = this.describeAbilities();

        result.add("supportedVersions", McpJson.strings(McpVersions.MODERN, McpVersions.LEGACY));

        return cacheable(result);
    }

    private JsonObject initialize(McpCall call)
    {
        JsonObject result = this.describeAbilities();

        result.addProperty("protocolVersion", McpVersions.negotiate(McpCall.readString(call.params(), "protocolVersion")));
        result.add("serverInfo", this.describeServer());

        return result;
    }

    private JsonObject listTools(McpCall call) throws McpProtocolException
    {
        JsonElement cursor = call.params().get("cursor");

        /* The list is always whole, so no cursor was ever given */
        if (cursor != null && !cursor.isJsonNull())
        {
            throw new McpProtocolException(call.modern() ? 400 : 200, McpProtocolException.INVALID_PARAMS, "Unknown cursor");
        }

        JsonArray tools = new JsonArray();
        JsonObject result = new JsonObject();

        this.tools.list().forEach((tool) -> tools.add(tool.describe()));
        result.add("tools", tools);

        return result;
    }

    private JsonObject callTool(McpCall call) throws McpProtocolException
    {
        String name = McpCall.readString(call.params(), "name");
        JsonElement arguments = call.params().get("arguments");

        if (arguments == null || arguments instanceof JsonNull)
        {
            arguments = new JsonObject();
        }

        if (name == null || !this.tools.has(name) || !arguments.isJsonObject())
        {
            String reason = name == null || !arguments.isJsonObject() ? "A tool call needs a name and an object of arguments" : "Unknown tool: " + name;

            throw new McpProtocolException(200, McpProtocolException.INVALID_PARAMS, reason);
        }

        McpToolResult result = this.tools.call(name, arguments.getAsJsonObject());

        return result.toJson();
    }

    private JsonObject describeAbilities()
    {
        JsonObject capabilities = new JsonObject();
        JsonObject result = new JsonObject();

        capabilities.add("tools", new JsonObject());
        result.add("capabilities", capabilities);
        result.addProperty("instructions", this.info.instructions().get());

        return result;
    }

    private JsonObject describeServer()
    {
        JsonObject server = new JsonObject();

        server.addProperty("name", this.info.name());
        server.addProperty("version", this.info.version());

        return server;
    }

    private static JsonObject cacheable(JsonObject result)
    {
        result.addProperty("ttlMs", CACHE_MS);
        result.addProperty("cacheScope", "private");

        return result;
    }
}
