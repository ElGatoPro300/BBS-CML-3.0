package mchorse.bbs_mod.mcp.protocol;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** An HTTP request, without the server that received it. The names of its headers have no case. */
public record McpRequest(String method, Map<String, String> headers, String body)
{
    public McpRequest
    {
        Map<String, String> lowerCase = new HashMap<>();

        headers.forEach((name, value) -> lowerCase.put(name.toLowerCase(Locale.ROOT), value));

        headers = Map.copyOf(lowerCase);
    }

    /** @return the value of a header, or null */
    public String header(String name)
    {
        return this.headers.get(name.toLowerCase(Locale.ROOT));
    }
}
