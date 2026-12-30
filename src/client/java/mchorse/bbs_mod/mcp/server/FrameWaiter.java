package mchorse.bbs_mod.mcp.server;

import mchorse.bbs_mod.mcp.tools.McpToolException;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;

/** Lets a tool wait until what it changed has been drawn. */
public final class FrameWaiter
{
    private static final long TIMEOUT_MS = 5000L;

    /** The actors of a film are made again on a tick, and many frames can go by before it */
    private static final long SETTLE_MS = 200L;

    private long frames;

    public void register()
    {
        WorldRenderEvents.END_MAIN.register((context) -> this.onFrame());
    }

    private synchronized void onFrame()
    {
        this.frames += 1L;
        this.notifyAll();
    }

    /** Not for the client thread, which draws the frames */
    public synchronized void await(int count) throws InterruptedException
    {
        long target = this.frames + count;
        long start = System.currentTimeMillis();
        long end = start + TIMEOUT_MS;
        long settled = start + SETTLE_MS;

        while (this.frames < target || System.currentTimeMillis() < settled)
        {
            long left = end - System.currentTimeMillis();

            if (left <= 0L)
            {
                throw new McpToolException("The game is not drawing the world: its window may be minimized");
            }

            this.wait(left);
        }
    }
}
