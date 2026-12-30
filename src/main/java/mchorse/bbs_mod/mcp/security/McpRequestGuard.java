package mchorse.bbs_mod.mcp.security;

import mchorse.bbs_mod.mcp.protocol.McpRequest;
import mchorse.bbs_mod.mcp.protocol.McpResponse;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Decides who can talk to the server. Any page open in a browser can send requests to this computer, so listening only
 * on it is not enough: the host and the origin have to be local, and the token has to be there.
 */
public final class McpRequestGuard
{
    /** Enough for a texture in Base64; the server must stop reading there, not after it */
    public static final int MAX_BODY = 16 * 1024 * 1024;

    private static final String SCHEME = "bearer ";
    private static final Set<String> LOCAL_HOSTS = Set.of("127.0.0.1", "localhost");

    private final int port;
    private final McpToken token;

    public McpRequestGuard(int port, McpToken token)
    {
        this.port = port;
        this.token = token;
    }

    /**
     * Only needs the method and the headers, so it is asked before the body is read.
     *
     * @return the refusal, or null when the request can go on
     */
    public McpResponse check(McpRequest request)
    {
        if (!this.isLocalHost(request.header("Host")) || !isLocalOrigin(request.header("Origin")))
        {
            return McpResponse.empty(403);
        }

        if (!this.isAuthorized(request.header("Authorization")))
        {
            return new McpResponse(401, Map.of("WWW-Authenticate", "Bearer"), "");
        }

        if (!request.method().equals("POST"))
        {
            return new McpResponse(405, Map.of("Allow", "POST"), "");
        }

        return null;
    }

    private boolean isLocalHost(String host)
    {
        if (host == null)
        {
            return false;
        }

        String suffix = ":" + this.port;

        return host.endsWith(suffix) && LOCAL_HOSTS.contains(host.substring(0, host.length() - suffix.length()).toLowerCase(Locale.ROOT));
    }

    /** Programs send no origin. A browser does, and only a page served by this computer is let through */
    private static boolean isLocalOrigin(String origin)
    {
        if (origin == null)
        {
            return true;
        }

        try
        {
            URI uri = new URI(origin);
            String host = uri.getHost();
            boolean web = "http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme());

            return web && host != null && uri.getUserInfo() == null && LOCAL_HOSTS.contains(host.toLowerCase(Locale.ROOT));
        }
        catch (URISyntaxException exception)
        {
            return false;
        }
    }

    private boolean isAuthorized(String authorization)
    {
        return authorization != null && authorization.regionMatches(true, 0, SCHEME, 0, SCHEME.length())
            && this.token.matches(authorization.substring(SCHEME.length()).trim());
    }
}
