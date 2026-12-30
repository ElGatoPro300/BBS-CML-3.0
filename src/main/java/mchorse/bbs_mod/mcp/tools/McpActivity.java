package mchorse.bbs_mod.mcp.tools;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.LongSupplier;

/** The latest calls, so the user can see what a program does. It is written by the server and read by the interface. */
public final class McpActivity
{
    private static final int MAX_ENTRIES = 200;

    private final LongSupplier clock;
    private final Deque<Entry> entries = new ArrayDeque<>();

    /** @param clock the time in milliseconds */
    public McpActivity(LongSupplier clock)
    {
        this.clock = clock;
    }

    public synchronized void add(McpTool tool, McpToolResult result)
    {
        this.entries.addFirst(new Entry(this.clock.getAsLong(), tool.name(), !result.isError()));

        if (this.entries.size() > MAX_ENTRIES)
        {
            this.entries.removeLast();
        }
    }

    /** @return the calls, the latest one first */
    public synchronized List<Entry> getEntries()
    {
        return new ArrayList<>(this.entries);
    }

    public synchronized boolean isRecent(long milliseconds)
    {
        return !this.entries.isEmpty() && this.clock.getAsLong() - this.entries.getFirst().time() < milliseconds;
    }

    public record Entry(long time, String tool, boolean succeeded)
    {}
}
