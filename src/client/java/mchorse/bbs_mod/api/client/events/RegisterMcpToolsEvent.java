package mchorse.bbs_mod.api.client.events;

import mchorse.bbs_mod.api.Experimental;
import mchorse.bbs_mod.mcp.tools.McpTool;
import mchorse.bbs_mod.mcp.tools.McpToolRegistry;

/**
 * Posted on the client when the game has started, once BBS has registered the tools of its MCP server.
 *
 * <p>The schema of a tool is made with {@link JsonSchemaBuilder}. Its handler runs on a thread of the server: use
 * {@link ClientThreadCall} for anything of the game. Start the name with the id of the addon, as in
 * {@code my_addon_do_it}: a name that is taken is refused. What cannot be undone has to ask for a confirmation.</p>
 */
@Experimental
public final class RegisterMcpToolsEvent
{
    private final McpToolRegistry registry;

    public RegisterMcpToolsEvent(McpToolRegistry registry)
    {
        this.registry = registry;
    }

    public void register(McpTool tool)
    {
        this.registry.register(tool);
    }
}
