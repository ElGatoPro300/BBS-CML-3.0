package mchorse.bbs_mod.mcp.protocol;

import java.util.Map;

/** The HTTP answer to a {@link McpRequest}. An empty body is sent without a content type, any other is JSON. */
public record McpResponse(int status, Map<String, String> headers, String body)
{
    public static McpResponse empty(int status)
    {
        return new McpResponse(status, Map.of(), "");
    }

    public static McpResponse json(int status, String body)
    {
        return new McpResponse(status, Map.of(), body);
    }
}
