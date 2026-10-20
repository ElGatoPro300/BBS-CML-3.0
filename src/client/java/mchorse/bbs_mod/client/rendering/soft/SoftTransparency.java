package mchorse.bbs_mod.client.rendering.soft;

/**
 * The soft transparency services of the client, built once: renderers ask the
 * gate and submit to a queue, the scheduler flushes the queues on the world events.
 * <ul>
 *     <li>The <b>soft queue</b> holds translucent draws, drawn back to front inside the world render.</li>
 *     <li>The <b>post-composite queue</b> holds the draws that opt out of the shader pack lighting (No shading):
 *     under Iris they are drawn after the pack composed the frame.</li>
 * </ul>
 */
public class SoftTransparency
{
    private final SoftDrawQueue queue = new SoftDrawQueue();
    private final SoftDrawQueue postComposite = new SoftDrawQueue();
    private final SoftDrawGate gate = new SoftDrawGate(this.queue, this.postComposite);
    private final SoftFlushScheduler scheduler = new SoftFlushScheduler(this.queue, this.postComposite, new SoftEntryRunner(), new PostCompositeDepth());

    public SoftDrawQueue getQueue()
    {
        return this.queue;
    }

    public SoftDrawQueue getPostComposite()
    {
        return this.postComposite;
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
