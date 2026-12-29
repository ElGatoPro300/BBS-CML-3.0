package mchorse.bbs_mod.mcp.protocol;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * One JSON-RPC message, once its envelope and its version are known to be right.
 *
 * @param id null in a notification, which gets no answer
 * @param modern whether the version is one without a handshake
 */
record McpCall(JsonPrimitive id, String method, JsonObject params, boolean modern)
{
    private static final String META_VERSION = "io.modelcontextprotocol/protocolVersion";
    private static final String META_CAPABILITIES = "io.modelcontextprotocol/clientCapabilities";
    private static final String BASE64_PREFIX = "=?base64?";
    private static final String BASE64_SUFFIX = "?=";

    static JsonObject parseEnvelope(String body) throws McpProtocolException
    {
        JsonElement message;

        try
        {
            message = JsonParser.parseString(body);
        }
        catch (JsonParseException exception)
        {
            throw new McpProtocolException(400, McpProtocolException.PARSE_ERROR, "The body is not JSON");
        }

        if (!message.isJsonObject())
        {
            throw new McpProtocolException(400, McpProtocolException.INVALID_REQUEST, "The body must be one JSON-RPC message");
        }

        return message.getAsJsonObject();
    }

    /** @return the id to answer to, or null when there is none that can be used */
    static JsonPrimitive readId(JsonObject message)
    {
        JsonElement id = message.get("id");

        return id instanceof JsonPrimitive primitive && !primitive.isBoolean() ? primitive : null;
    }

    static McpCall read(McpRequest request, JsonObject message) throws McpProtocolException
    {
        JsonPrimitive id = readId(message);
        String method = readString(message, "method");

        if (!"2.0".equals(readString(message, "jsonrpc")) || method == null || (message.has("id") && id == null))
        {
            throw new McpProtocolException(400, McpProtocolException.INVALID_REQUEST, "Not a JSON-RPC 2.0 request");
        }

        JsonElement params = message.get("params");

        if (params != null && !params.isJsonObject())
        {
            throw new McpProtocolException(400, McpProtocolException.INVALID_PARAMS, "The parameters must be an object");
        }

        JsonObject object = params == null ? new JsonObject() : params.getAsJsonObject();

        /* A notification has no version of its own: the protocol defines none of its headers */
        return new McpCall(id, method, object, id != null && readEra(request, method, object));
    }

    /** @return whether the version of the request is a modern one; one that is not understood is refused */
    private static boolean readEra(McpRequest request, String method, JsonObject params) throws McpProtocolException
    {
        JsonObject meta = params.get("_meta") instanceof JsonObject object ? object : new JsonObject();
        String header = request.header("MCP-Protocol-Version");
        String version = readString(meta, META_VERSION);

        if (version == null)
        {
            /* The handshake settles the version by itself, whatever the header says */
            if (header == null || method.equals("initialize") || McpVersions.isLegacy(header))
            {
                return false;
            }

            requireSupported(header);

            throw new McpProtocolException(400, McpProtocolException.INVALID_PARAMS, "Missing _meta field: " + META_VERSION);
        }

        requireHeader("MCP-Protocol-Version", header, version);
        requireSupported(version);

        if (McpVersions.isLegacy(version))
        {
            return false;
        }

        if (!(meta.get(META_CAPABILITIES) instanceof JsonObject))
        {
            throw new McpProtocolException(400, McpProtocolException.INVALID_PARAMS, "Missing _meta field: " + META_CAPABILITIES);
        }

        requireHeader("Mcp-Method", request.header("Mcp-Method"), method);

        if (method.equals("tools/call"))
        {
            requireHeader("Mcp-Name", decodeHeader(request.header("Mcp-Name")), readString(params, "name"));
        }

        return true;
    }

    private static void requireSupported(String version) throws McpProtocolException
    {
        if (McpVersions.isModern(version) || McpVersions.isLegacy(version))
        {
            return;
        }

        JsonObject data = new JsonObject();

        data.add("supported", McpJson.strings(McpVersions.MODERN, McpVersions.LEGACY));
        data.addProperty("requested", version);

        throw new McpProtocolException(400, McpProtocolException.UNSUPPORTED_VERSION, "Unsupported protocol version", data);
    }

    private static void requireHeader(String name, String header, String body) throws McpProtocolException
    {
        if (header == null || !header.equals(body))
        {
            throw new McpProtocolException(400, McpProtocolException.HEADER_MISMATCH, "Header mismatch: " + name + " does not match the body");
        }
    }

    private static String decodeHeader(String value) throws McpProtocolException
    {
        if (value == null || value.length() < BASE64_PREFIX.length() + BASE64_SUFFIX.length()
            || !value.startsWith(BASE64_PREFIX) || !value.endsWith(BASE64_SUFFIX))
        {
            return value;
        }

        try
        {
            String encoded = value.substring(BASE64_PREFIX.length(), value.length() - BASE64_SUFFIX.length());

            return new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8);
        }
        catch (IllegalArgumentException exception)
        {
            throw new McpProtocolException(400, McpProtocolException.HEADER_MISMATCH, "Header mismatch: Mcp-Name is not valid Base64");
        }
    }

    static String readString(JsonObject object, String key)
    {
        return object.get(key) instanceof JsonPrimitive primitive && primitive.isString() ? primitive.getAsString() : null;
    }
}
