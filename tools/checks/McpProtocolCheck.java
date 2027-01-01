import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ByteArrayType;
import mchorse.bbs_mod.data.types.ByteType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.FloatType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.LongType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.mcp.protocol.McpDispatcher;
import mchorse.bbs_mod.mcp.protocol.McpRequest;
import mchorse.bbs_mod.mcp.protocol.McpResponse;
import mchorse.bbs_mod.mcp.protocol.McpServerInfo;
import mchorse.bbs_mod.mcp.security.McpAccess;
import mchorse.bbs_mod.mcp.security.McpRateLimit;
import mchorse.bbs_mod.mcp.security.McpRequestGuard;
import mchorse.bbs_mod.mcp.security.McpToken;
import mchorse.bbs_mod.mcp.tools.DataJson;
import mchorse.bbs_mod.mcp.tools.JsonSchemaBuilder;
import mchorse.bbs_mod.mcp.tools.JsonSchemaValidator;
import mchorse.bbs_mod.mcp.tools.McpPermission;
import mchorse.bbs_mod.mcp.tools.McpTool;
import mchorse.bbs_mod.mcp.tools.McpToolException;
import mchorse.bbs_mod.mcp.tools.McpToolRegistry;
import mchorse.bbs_mod.mcp.tools.McpToolResult;
import mchorse.bbs_mod.mcp.tools.McpToolRunner;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Checks who gets into the MCP server, what the permissions stop, both eras of the protocol and the JSON of the data. */
public final class McpProtocolCheck
{
    private static final String MODERN = "2026-07-28";
    private static final int PORT = 25599;

    private static int failures;

    private static McpAccess access = McpAccess.READ_ONLY;
    private static boolean accepts;
    private static int asked;
    private static int deleted;
    private static long clock;

    public static void main(String[] args)
    {
        guard();
        modern();
        legacy();
        permissions();
        rate();
        schemas();
        data();

        if (failures > 0)
        {
            throw new IllegalStateException(failures + " check(s) failed");
        }

        System.out.println("McpProtocolCheck passed");
    }

    /* Who gets in */

    private static void guard()
    {
        McpToken token = McpToken.generate();
        McpRequestGuard guard = new McpRequestGuard(PORT, token);
        String good = "Bearer " + token.reveal();

        expect("a local program", status(guard, "POST", "127.0.0.1:25599", null, good) == 0);
        expect("by name, and a page of this computer", status(guard, "POST", "localhost:25599", "http://localhost:6274", good) == 0);
        expect("no token", status(guard, "POST", "127.0.0.1:25599", null, null) == 401);
        expect("a wrong token", status(guard, "POST", "127.0.0.1:25599", null, good + "x") == 401 && status(guard, "POST", "127.0.0.1:25599", null, "Bearer ") == 401
            && status(guard, "POST", "127.0.0.1:25599", null, token.reveal()) == 401);

        for (String origin : List.of("https://example.com", "null", "", "http://localhost.example.com", "http://localhost@example.com", "http://127.0.0.1.example.com", "file://localhost"))
        {
            expect("the origin '" + origin + "'", status(guard, "POST", "127.0.0.1:25599", origin, good) == 403);
        }

        for (String host : List.of("example.com:25599", "127.0.0.1", "127.0.0.1:80", "localhost.example.com:25599", "example.com:80:25599", ""))
        {
            expect("the host '" + host + "'", status(guard, "POST", host, null, good) == 403);
        }

        expect("no host", status(guard, "POST", null, null, good) == 403);
        expect("only POST", status(guard, "GET", "127.0.0.1:25599", null, good) == 405);
        expect("a method says nothing without a token", status(guard, "GET", "127.0.0.1:25599", null, null) == 401);
        expect("a token does not show", !token.toString().contains(token.reveal()) && !McpToken.generate().reveal().equals(token.reveal()));
        expect("a saved token", McpToken.parse(token.reveal() + "\n").matches(token.reveal()) && McpToken.parse("") == null && McpToken.parse(null) == null);
    }

    private static int status(McpRequestGuard guard, String method, String host, String origin, String authorization)
    {
        Map<String, String> headers = new HashMap<>();

        put(headers, "HOST", host);
        put(headers, "origin", origin);
        put(headers, "Authorization", authorization);

        McpResponse response = guard.check(new McpRequest(method, headers, ""));

        return response == null ? 0 : response.status();
    }

    /* Protocol */

    private static void modern()
    {
        McpDispatcher dispatcher = createDispatcher(100);
        JsonObject discover = result(send(dispatcher, MODERN, "server/discover", "{}"));

        expect("discover", discover.get("resultType").getAsString().equals("complete") && discover.get("supportedVersions").toString().contains(MODERN)
            && discover.getAsJsonObject("capabilities").has("tools") && discover.has("ttlMs") && discover.has("cacheScope")
            && discover.getAsJsonObject("_meta").getAsJsonObject("io.modelcontextprotocol/serverInfo").get("version").getAsString().equals("3.1"));

        JsonObject call = result(send(dispatcher, MODERN, "tools/call", "{\"name\":\"echo\",\"arguments\":{\"text\":\"hi <b>\"}}"));

        expect("a call", text(call).equals("hi <b>") && !call.get("isError").getAsBoolean() && call.get("resultType").getAsString().equals("complete"));
        expect("an unknown method", send(dispatcher, MODERN, "resources/list", "{}").status() == 404 && code(send(dispatcher, MODERN, "resources/list", "{}")) == -32601);
        expect("the handshake is gone", send(dispatcher, MODERN, "initialize", "{}").status() == 404);
        expect("an unknown tool", code(send(dispatcher, MODERN, "tools/call", "{\"name\":\"nothing\"}")) == -32602);

        McpResponse version = send(dispatcher, "1900-01-01", "tools/list", "{}");

        expect("an unknown version", version.status() == 400 && code(version) == -32022 && version.body().contains("\"supported\"") && version.body().contains("\"requested\":\"1900-01-01\""));

        String body = message("tools/call", "{\"name\":\"echo\",\"arguments\":{\"text\":\"a\"}}", MODERN);

        expect("headers that match", post(dispatcher, body, MODERN, "tools/call", "echo").status() == 200);
        expect("an encoded name", post(dispatcher, body, MODERN, "tools/call", "=?base64?ZWNobw==?=").status() == 200);

        for (McpResponse response : List.of(post(dispatcher, body, MODERN, "tools/list", "echo"), post(dispatcher, body, MODERN, "tools/call", "delete"),
            post(dispatcher, body, MODERN, "tools/call", null), post(dispatcher, body, MODERN, null, "echo"), post(dispatcher, body, null, "tools/call", "echo"),
            post(dispatcher, body, "2025-11-25", "tools/call", "echo"), post(dispatcher, body, MODERN, "tools/call", "=?base64?*?=")))
        {
            expect("headers that lie: " + response.body(), response.status() == 400 && code(response) == -32020);
        }

        McpResponse noMeta = post(dispatcher, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}", MODERN, "tools/list", null);

        expect("a version only in the header", noMeta.status() == 400 && code(noMeta) == -32602);
        expect("no abilities of the client", code(post(dispatcher, body.replace("clientCapabilities", "other"), MODERN, "tools/call", "echo")) == -32602);
    }

    private static void legacy()
    {
        McpDispatcher dispatcher = createDispatcher(100);
        String initialize = "{\"jsonrpc\":\"2.0\",\"id\":\"a\",\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"%s\",\"capabilities\":{},\"clientInfo\":{\"name\":\"x\",\"version\":\"1\"}}}";
        JsonObject result = result(post(dispatcher, initialize.formatted("2025-06-18"), null, null, null));

        expect("a handshake", result.get("protocolVersion").getAsString().equals("2025-06-18") && result.getAsJsonObject("serverInfo").get("name").getAsString().equals("bbs") && !result.has("resultType"));
        expect("the newest one with a handshake", result(post(dispatcher, initialize.formatted("2099-01-01"), null, null, null)).get("protocolVersion").getAsString().equals("2025-11-25"));
        expect("a notification", post(dispatcher, "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}", "2025-11-25", null, null).equals(McpResponse.empty(202)));
        expect("a ping", result(post(dispatcher, "{\"jsonrpc\":\"2.0\",\"id\":0,\"method\":\"ping\"}", "2025-11-25", null, null)).size() == 0);
        expect("a list without a version", result(post(dispatcher, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}", null, null, null)).getAsJsonArray("tools").size() == 1);
        expect("an unknown version", code(post(dispatcher, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}", "1900-01-01", null, null)) == -32022);

        McpResponse unknown = post(dispatcher, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"prompts/list\"}", "2025-11-25", null, null);

        expect("an unknown method is not a lost session", unknown.status() == 200 && code(unknown) == -32601);

        for (String broken : List.of("", "{", "[]", "3", "{}", "{\"jsonrpc\":\"2.0\",\"id\":{},\"method\":\"ping\"}", "{\"jsonrpc\":\"2.0\",\"id\":null,\"method\":\"ping\"}",
            "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"ping\",\"params\":[]}", "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{}}", "[".repeat(200000)))
        {
            McpResponse response = post(dispatcher, broken, "2025-11-25", null, null);

            expect("a broken message: " + broken.substring(0, Math.min(40, broken.length())), response.status() == 400 && code(response) < 0);
        }
    }

    /* Permissions */

    private static void permissions()
    {
        McpDispatcher dispatcher = createDispatcher(100);
        String delete = "{\"name\":\"delete\",\"arguments\":{\"id\":\"a\"}}";

        access = McpAccess.READ_ONLY;
        expect("what is not allowed is not listed", result(send(dispatcher, MODERN, "tools/list", "{}")).getAsJsonArray("tools").size() == 1);
        expect("nor run", isError(send(dispatcher, MODERN, "tools/call", delete)) && asked == 0 && deleted == 0);

        access = new McpAccess(Set.of(McpPermission.READ, McpPermission.FILES));
        expect("it is listed at once", result(send(dispatcher, MODERN, "tools/list", "{}")).getAsJsonArray("tools").size() == 2);
        expect("the user says no", isError(send(dispatcher, MODERN, "tools/call", delete)) && asked == 1 && deleted == 0);

        expect("bad arguments do not reach the user", isError(send(dispatcher, MODERN, "tools/call", "{\"name\":\"delete\",\"arguments\":{\"id\":1}}")) && asked == 1);

        accepts = true;
        expect("the user says yes", !isError(send(dispatcher, MODERN, "tools/call", delete)) && asked == 2 && deleted == 1);

        access = McpAccess.NONE;
        expect("nothing at all", isError(send(dispatcher, MODERN, "tools/call", "{\"name\":\"echo\",\"arguments\":{\"text\":\"a\"}}")));

        access = McpAccess.READ_ONLY;

        McpResponse failure = send(dispatcher, MODERN, "tools/call", "{\"name\":\"echo\",\"arguments\":{\"text\":\"fail\"}}");
        McpResponse crash = send(dispatcher, MODERN, "tools/call", "{\"name\":\"echo\",\"arguments\":{\"text\":\"crash\"}}");

        expect("a failure tells why", isError(failure) && text(result(failure)).equals("why"));
        expect("a crash keeps its details", isError(crash) && !crash.body().contains("secret"));
    }

    private static void rate()
    {
        McpDispatcher dispatcher = createDispatcher(2);
        String echo = "{\"name\":\"echo\",\"arguments\":{\"text\":\"a\"}}";

        expect("two calls", !isError(send(dispatcher, MODERN, "tools/call", echo)) && !isError(send(dispatcher, MODERN, "tools/call", echo)));
        expect("not a third", isError(send(dispatcher, MODERN, "tools/call", echo)));

        clock += 1000000000L;
        expect("one second later", !isError(send(dispatcher, MODERN, "tools/call", echo)));
    }

    /* Data */

    private static void schemas()
    {
        JsonObject schema = new JsonSchemaBuilder().integer("tick", "Tick", 0L, 100L).optional().choice("mode", "Mode", List.of("a", "b"))
            .objects("keys", "Keys", new JsonSchemaBuilder().number("value", "Value").optional().data("data", "Data")).build();

        for (String good : List.of("{\"tick\":0}", "{\"tick\":5.0,\"mode\":\"a\"}", "{\"tick\":1,\"keys\":[{\"value\":0.5,\"data\":[1]}]}"))
        {
            expect("good arguments " + good, JsonSchemaValidator.validate(schema, JsonParser.parseString(good)) == null);
        }

        for (String bad : List.of("{}", "{\"tick\":101}", "{\"tick\":1.5}", "{\"tick\":\"1\"}", "{\"tick\":null}", "{\"tick\":1e999999999}", "{\"tick\":NaN}", "{\"tick\":1,\"mode\":\"c\"}",
            "{\"tick\":1,\"other\":1}", "{\"tick\":1,\"keys\":[{}]}", "{\"tick\":1,\"keys\":{}}", "[]"))
        {
            expect("bad arguments " + bad, JsonSchemaValidator.validate(schema, JsonParser.parseString(bad)) != null);
        }
    }

    private static void data()
    {
        MapType map = new MapType();
        ListType list = new ListType();

        list.addFloat(0.1F);
        list.addFloat(2F);
        map.put("list", list);
        map.putFloat("float", 1F);
        map.putDouble("double", 3D);
        map.putInt("int", -4);
        map.putLong("long", 5L);
        map.putShort("short", (short) 6);
        map.putBool("bool", true);
        map.putString("string", "ñ \"7\"");
        map.putByteArray("bytes", new byte[] {-1, 2});

        JsonElement json = JsonParser.parseString(DataJson.toJson(map).toString());

        expect("there and back with its types", DataJson.toData(json, map).equals(map));
        expect("not a number", DataJson.toJson(new FloatType(Float.NaN)).toString().equals("\"NaN\"") && Float.isNaN(read("\"NaN\"", new FloatType()).asNumeric().floatValue()));
        expect("a float is short", json.getAsJsonObject().getAsJsonArray("list").get(0).toString().equals("0.1"));

        expect("a longer list", read("[1,2,3]", list).asList().get(2) instanceof FloatType);
        expect("a flag", read("true", new ByteType(false)).equals(new ByteType(true)));
        expect("without data before", read("1", null) instanceof IntType && read("1.5", null) instanceof DoubleType && read("5000000000", null) instanceof LongType
            && read("[1]", null) instanceof ListType && read("\"NaN\"", null) instanceof StringType);
        expect("what does not fit keeps its value", read("1.5", new IntType(1)).asNumeric().doubleValue() == 1.5D && read("300", new ByteType()).asNumeric().intValue() == 300
            && read("1e60", new FloatType()).asNumeric().doubleValue() == 1e60D && read("9223372036854775807", new LongType()).asNumeric().longValue() == Long.MAX_VALUE);

        for (String bad : List.of("null", "{\"a\":null}", "1e999", "[".repeat(300) + "]".repeat(300)))
        {
            expect("refused: " + bad.substring(0, Math.min(20, bad.length())), refuses(bad, null));
        }

        expect("bytes out of range", refuses("[300]", new ByteArrayType()) && refuses("[\"a\"]", new ByteArrayType()));
    }

    private static BaseType read(String json, BaseType current)
    {
        return DataJson.toData(JsonParser.parseString(json), current);
    }

    private static boolean refuses(String json, BaseType current)
    {
        try
        {
            read(json, current);

            return false;
        }
        catch (IllegalArgumentException | JsonParseException exception)
        {
            /* The Gson of the newer versions already refuses what is too deep */
            return true;
        }
    }

    /* Helpers */

    private static McpDispatcher createDispatcher(int calls)
    {
        McpToolRegistry registry = new McpToolRegistry();

        registry.register(new McpTool("echo", "Repeats", McpPermission.READ, new JsonSchemaBuilder().string("text", "Text").build(), (arguments) ->
        {
            String text = arguments.get("text").getAsString();

            if (text.equals("fail"))
            {
                throw new McpToolException("why");
            }
            else if (text.equals("crash"))
            {
                throw new IllegalStateException("secret (this one is expected)");
            }

            return McpToolResult.text(text);
        }));
        registry.register(new McpTool("delete", "Deletes", McpPermission.FILES, new JsonSchemaBuilder().string("id", "Id").build(), (arguments) -> true, (arguments) ->
        {
            deleted += 1;

            return McpToolResult.text("done");
        }));

        return new McpDispatcher(new McpServerInfo("bbs", "3.1", () -> "Help"), new McpToolRunner(registry, () -> access, new McpRateLimit(calls, () -> clock), (tool, arguments) ->
        {
            asked += 1;

            return accepts;
        }, (tool, result) -> {}));
    }

    private static McpResponse send(McpDispatcher dispatcher, String version, String method, String params)
    {
        JsonObject object = JsonParser.parseString(params).getAsJsonObject();

        return post(dispatcher, message(method, params, version), version, method, object.has("name") ? object.get("name").getAsString() : null);
    }

    private static String message(String method, String params, String version)
    {
        JsonObject message = new JsonObject();
        JsonObject object = JsonParser.parseString(params).getAsJsonObject();
        JsonObject meta = new JsonObject();

        meta.addProperty("io.modelcontextprotocol/protocolVersion", version);
        meta.add("io.modelcontextprotocol/clientCapabilities", new JsonObject());
        object.add("_meta", meta);
        message.addProperty("jsonrpc", "2.0");
        message.addProperty("id", 7);
        message.addProperty("method", method);
        message.add("params", object);

        return message.toString();
    }

    private static McpResponse post(McpDispatcher dispatcher, String body, String version, String method, String name)
    {
        Map<String, String> headers = new HashMap<>();

        put(headers, "mcp-protocol-version", version);
        put(headers, "Mcp-Method", method);
        put(headers, "Mcp-Name", name);

        return dispatcher.handle(new McpRequest("POST", headers, body));
    }

    private static void put(Map<String, String> headers, String name, String value)
    {
        if (value != null)
        {
            headers.put(name, value);
        }
    }

    private static JsonObject result(McpResponse response)
    {
        JsonObject message = JsonParser.parseString(response.body()).getAsJsonObject();

        if (!message.has("result"))
        {
            throw new IllegalStateException("Not a result: " + response);
        }

        return message.getAsJsonObject("result");
    }

    private static int code(McpResponse response)
    {
        JsonObject message = JsonParser.parseString(response.body()).getAsJsonObject();

        return message.has("error") ? message.getAsJsonObject("error").get("code").getAsInt() : 0;
    }

    private static boolean isError(McpResponse response)
    {
        return result(response).get("isError").getAsBoolean();
    }

    private static String text(JsonObject result)
    {
        return result.getAsJsonArray("content").get(0).getAsJsonObject().get("text").getAsString();
    }

    private static void expect(String name, boolean condition)
    {
        if (!condition)
        {
            failures += 1;
            System.err.println("FAILED: " + name);
        }
    }
}
