package mchorse.bbs_mod.mcp.tools;

import mchorse.bbs_mod.mcp.security.McpAccess;
import mchorse.bbs_mod.mcp.security.McpRateLimit;

import com.google.gson.JsonObject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/** Runs a tool once everything allows it: the permissions, the rate, the schema and, when it needs it, the user. */
public final class McpToolRunner
{
    private static final Logger LOGGER = LoggerFactory.getLogger(McpToolRunner.class);

    private final McpToolRegistry registry;
    private final Supplier<McpAccess> access;
    private final McpRateLimit rate;
    private final Confirmation confirmation;
    private final BiConsumer<McpTool, McpToolResult> listener;

    /**
     * @param access asked on every call, so a permission that the user takes away is gone at once
     * @param listener told about every call when it ends, on the thread that made it
     */
    public McpToolRunner(McpToolRegistry registry, Supplier<McpAccess> access, McpRateLimit rate, Confirmation confirmation, BiConsumer<McpTool, McpToolResult> listener)
    {
        this.registry = registry;
        this.access = access;
        this.rate = rate;
        this.confirmation = confirmation;
        this.listener = listener;
    }

    /** @return the tools that the user allows */
    public List<McpTool> list()
    {
        McpAccess access = this.access.get();

        return this.registry.getAll().stream().filter((tool) -> access.allows(tool.permission())).toList();
    }

    public boolean has(String name)
    {
        return this.registry.get(name) != null;
    }

    public McpToolResult call(String name, JsonObject arguments)
    {
        McpTool tool = this.registry.get(name);
        McpToolResult result = this.run(tool, arguments);

        this.listener.accept(tool, result);

        return result;
    }

    private McpToolResult run(McpTool tool, JsonObject arguments)
    {
        if (!this.access.get().allows(tool.permission()))
        {
            return McpToolResult.error("The user has not allowed the permission \"" + tool.permission().id + "\" in the settings");
        }

        if (!this.rate.tryAcquire())
        {
            return McpToolResult.error("Too many calls: wait a second and group the changes in fewer calls");
        }

        String problem = JsonSchemaValidator.validate(tool.schema(), arguments);

        if (problem != null)
        {
            return McpToolResult.error("Invalid arguments: " + problem);
        }

        try
        {
            if (tool.confirmation().test(arguments) && !this.confirmation.ask(tool, arguments))
            {
                return McpToolResult.error("The user did not accept this call");
            }

            return tool.handler().call(arguments);
        }
        catch (McpToolException | IllegalArgumentException exception)
        {
            return McpToolResult.error(String.valueOf(exception.getMessage()));
        }
        catch (InterruptedException exception)
        {
            Thread.currentThread().interrupt();

            return McpToolResult.error("The server stopped");
        }
        catch (Exception exception)
        {
            LOGGER.error("The MCP tool {} failed", tool.name(), exception);

            return McpToolResult.error("The tool failed because of an internal error, which is in the log of the game");
        }
    }

    @FunctionalInterface
    public interface Confirmation
    {
        /** Asks the user in the game and waits. @return whether they accepted; no answer is a no */
        boolean ask(McpTool tool, JsonObject arguments) throws InterruptedException;
    }
}
