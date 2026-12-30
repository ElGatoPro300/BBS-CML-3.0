package mchorse.bbs_mod.mcp.tools;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The tools there are, in the order they were added: clients keep the list, and one that moves is read again. */
public final class McpToolRegistry
{
    private final Map<String, McpTool> tools = new LinkedHashMap<>();

    public synchronized void register(McpTool tool)
    {
        if (this.tools.putIfAbsent(tool.name(), tool) != null)
        {
            throw new IllegalArgumentException("There is already a tool called " + tool.name());
        }
    }

    /** @return the tool, or null */
    public synchronized McpTool get(String name)
    {
        return this.tools.get(name);
    }

    public synchronized List<McpTool> getAll()
    {
        return new ArrayList<>(this.tools.values());
    }
}
