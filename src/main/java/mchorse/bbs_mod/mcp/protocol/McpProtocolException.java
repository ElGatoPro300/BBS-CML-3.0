package mchorse.bbs_mod.mcp.protocol;

import com.google.gson.JsonObject;

/** A request that breaks the protocol. What a tool cannot do is a result of the tool, not this. */
final class McpProtocolException extends Exception
{
    static final int PARSE_ERROR = -32700;
    static final int INVALID_REQUEST = -32600;
    static final int METHOD_NOT_FOUND = -32601;
    static final int INVALID_PARAMS = -32602;
    static final int INTERNAL_ERROR = -32603;
    static final int HEADER_MISMATCH = -32020;
    static final int UNSUPPORTED_VERSION = -32022;

    final int status;
    final int code;
    final JsonObject data;

    McpProtocolException(int status, int code, String message)
    {
        this(status, code, message, null);
    }

    McpProtocolException(int status, int code, String message, JsonObject data)
    {
        super(message);

        this.status = status;
        this.code = code;
        this.data = data;
    }
}
