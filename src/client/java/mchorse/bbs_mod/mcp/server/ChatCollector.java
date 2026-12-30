package mchorse.bbs_mod.mcp.server;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;

import java.util.ArrayList;
import java.util.List;

/** Keeps what the game writes in the chat after a command, which is the only answer that a command has. */
public final class ChatCollector
{
    private static final int MAX_LINES = 50;

    private List<String> lines;

    public void register()
    {
        ClientReceiveMessageEvents.GAME.register((message, overlay) ->
        {
            if (!overlay)
            {
                this.add(message.getString());
            }
        });
    }

    public synchronized void start()
    {
        this.lines = new ArrayList<>();
    }

    public synchronized List<String> stop()
    {
        List<String> result = this.lines == null ? List.of() : this.lines;

        this.lines = null;

        return result;
    }

    private synchronized void add(String line)
    {
        if (this.lines != null && this.lines.size() < MAX_LINES)
        {
            this.lines.add(line);
        }
    }
}
