package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.effects.color.render.ColorReplayView;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGroupShells;
import mchorse.bbs_mod.rendering.soft.SoftBatch;
import mchorse.bbs_mod.rendering.soft.SoftDrawSpec;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.io.File;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The soft draws waiting for the flush of the current frame. It only keeps and
 * orders them; when and where they are drawn belongs to
 * {@link SoftFlushScheduler}, and how one entry is replayed to
 * {@link SoftEntryRunner}.
 */
public class SoftDrawQueue
{
    private final SoftBatch<SoftDrawEntry> batch = new SoftBatch<>();
    private boolean flushing;

    /** Whether a flush is running; draws made during it must stay live, never be queued again. */
    public boolean isFlushing()
    {
        return this.flushing;
    }

    public boolean isEmpty()
    {
        return this.batch.isEmpty();
    }

    /** Queues a draw, capturing the matrices and fog it will be replayed with. */
    public void submit(SoftDrawSpec spec, Runnable draw)
    {
        if (draw == null)
        {
            return;
        }

        SoftDrawEntry made = new SoftDrawEntry(
            new Matrix4f(RenderSystem.getProjectionMatrix()),
            new Matrix4f(RenderSystem.getModelViewMatrix()),
            SoftFogSnapshot.capture(),
            new Vector3f(RenderSystem.shaderLightDirections[0]),
            new Vector3f(RenderSystem.shaderLightDirections[1]),
            ColorReplayView.keeping(OutlineGroupShells.bind(draw))
        );

        if (PROBE_ON && new File("soft_probe.on").exists())
        {
            String where = StackWalker.getInstance().walk((frames) -> frames.map((f) -> f.getClassName().substring(f.getClassName().lastIndexOf('.') + 1) + "." + f.getMethodName() + ":" + f.getLineNumber()).filter((n) -> !n.startsWith("SoftDrawQueue") && !n.startsWith("SoftFlatDraw")).limit(2).collect(Collectors.joining(" < ")));

            TAGS.put(made, where);
        }

        this.batch.add(spec, made);
    }

    private static final boolean PROBE_ON = true;
    private static final Map<Object, String> TAGS = new IdentityHashMap<>();
    private static long lastProbe;

    public void beginFrame()
    {
        this.batch.clear();
        this.flushing = false;
    }

    /** Removes the queued draws and returns them back to front, marking the flush as running. */
    public List<SoftBatch.Entry<SoftDrawEntry>> beginFlush()
    {
        this.flushing = true;

        List<SoftBatch.Entry<SoftDrawEntry>> drained = this.batch.drain();

        if (!TAGS.isEmpty())
        {
            long now = System.nanoTime();

            if (now - lastProbe > 1_500_000_000L && !drained.isEmpty())
            {
                lastProbe = now;
                System.out.println("[BBS softq] ---- " + drained.size());

                for (int i = 0; i < drained.size(); i++)
                {
                    SoftBatch.Entry<SoftDrawEntry> e = drained.get(i);

                    System.out.println("[BBS softq] " + i + " rd=" + e.spec().key().renderDepth() + " d=" + String.format("%.3f", e.spec().key().distanceSq()) + " tie=" + e.spec().key().tieBreak() + " depthW=" + e.spec().depthWrite() + " depthT=" + e.spec().depthTest() + " " + TAGS.get(e.payload()));
                }
            }

            TAGS.clear();
        }

        return drained;
    }

    public void endFlush()
    {
        this.flushing = false;
    }
}
