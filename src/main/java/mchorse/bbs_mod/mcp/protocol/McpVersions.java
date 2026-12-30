package mchorse.bbs_mod.mcp.protocol;

import java.util.List;

/**
 * The revisions of the protocol that are understood. The modern ones carry their version in every request; the legacy
 * ones agree on it with a handshake.
 */
public final class McpVersions
{
    public static final List<String> MODERN = List.of("2026-07-28");
    public static final List<String> LEGACY = List.of("2025-11-25", "2025-06-18", "2025-03-26");

    /** What a request that names no version is taken for, as the protocol says */
    public static final String UNNAMED = "2025-03-26";

    public static boolean isModern(String version)
    {
        return MODERN.contains(version);
    }

    public static boolean isLegacy(String version)
    {
        return LEGACY.contains(version);
    }

    /** @return the version a handshake ends with: the one that was asked for, or the newest one with a handshake */
    public static String negotiate(String requested)
    {
        return isLegacy(requested) ? requested : LEGACY.get(0);
    }

    private McpVersions()
    {}
}
