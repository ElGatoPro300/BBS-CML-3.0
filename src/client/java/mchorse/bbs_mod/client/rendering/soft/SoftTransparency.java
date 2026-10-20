package mchorse.bbs_mod.client.rendering.soft;

/**
 * The soft transparency services of the client, built once: renderers ask the
 * gate and submit to the queue, the scheduler flushes it on the world events.
 */
public class SoftTransparency
{
    private final SoftDrawQueue queue = new SoftDrawQueue();
    private final SoftDrawGate gate = new SoftDrawGate(this.queue);
    private final SoftFlushScheduler scheduler = new SoftFlushScheduler(this.queue, new SoftEntryRunner());

    public SoftDrawQueue getQueue()
    {
        return this.queue;
    }

    public SoftDrawGate getGate()
    {
        return this.gate;
    }

    public SoftFlushScheduler getScheduler()
    {
        return this.scheduler;
    }
}
