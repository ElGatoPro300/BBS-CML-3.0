package mchorse.bbs_mod.mcp.security;

import mchorse.bbs_mod.mcp.tools.McpPermission;

import java.util.Set;

/** What the user lets the tools do at one moment. */
public record McpAccess(Set<McpPermission> permissions)
{
    public static final McpAccess NONE = new McpAccess(Set.of());
    public static final McpAccess READ_ONLY = new McpAccess(Set.of(McpPermission.READ));

    public McpAccess
    {
        permissions = Set.copyOf(permissions);
    }

    public boolean allows(McpPermission permission)
    {
        return this.permissions.contains(permission);
    }
}
