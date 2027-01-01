package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.api.client.events.SoftTransparencyEvents;
import mchorse.bbs_mod.effects.color.render.ColorReplayView;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGroupShells;
import mchorse.bbs_mod.graphics.DrawLook;
import mchorse.bbs_mod.platform.ProjectionKind;
import mchorse.bbs_mod.platform.ShaderFog;
import mchorse.bbs_mod.rendering.soft.SoftBatch;
import mchorse.bbs_mod.rendering.soft.SoftDrawSpec;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.List;
import java.util.function.Supplier;

/**
 * The soft draws waiting for the flush of the current frame. It only keeps and
 * orders them; when and where they are drawn belongs to
 * {@link SoftFlushScheduler}, and how one entry is replayed to
 * {@link SoftEntryRunner}.
 */
public class SoftDrawQueue
{
    private final SoftBatch<SoftDrawEntry> batch = new SoftBatch<>();
    private final Supplier<Supplier<Runnable>> retainerSource;
    private boolean flushing;

    public SoftDrawQueue()
    {
        this(null);
    }

    public SoftDrawQueue(Supplier<Supplier<Runnable>> retainerSource)
    {
        this.retainerSource = retainerSource;
    }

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
        this.submit(spec, draw, null, 0);
    }

    /** @param slices the form the draw is a slice of, or {@code null} */
    void submit(SoftDrawSpec spec, Runnable draw, SoftSlices slices, int slice)
    {
        if (draw == null)
        {
            return;
        }

        /* Addons wrap the draw itself; the scopes BBS keeps go around what they return */
        Runnable held = SoftTransparencyEvents.SUBMIT.invoker().wrap(draw);
        Supplier<Runnable> retainer = this.retainerSource != null ? this.retainerSource.get() : null;
        Runnable onRelease = retainer != null ? retainer.get() : null;

        this.batch.add(spec, new SoftDrawEntry(
            new Matrix4f(DrawLook.getProjection()),
            ProjectionKind.current(),
            new Matrix4f(RenderSystem.getModelViewMatrix()),
            ShaderFog.capture(),
            new Vector3f(DrawLook.getLights()[0]),
            new Vector3f(DrawLook.getLights()[1]),
            ColorReplayView.keeping(OutlineGroupShells.bind(SoftTransparencyBrightness.keeping(held))),
            onRelease, slices, slice
        ));
    }

    /**
     * Takes out what is queued so far, so the draws a framebuffer form queues while it fills its buffer are flushed into that buffer alone (see {@link SoftFlushScheduler#flushNested}); the held
     * ones are put back with {@link #restore} when it is done.
     */
    public List<SoftBatch.Entry<SoftDrawEntry>> hold()
    {
        return this.batch.drain();
    }

    public void restore(List<SoftBatch.Entry<SoftDrawEntry>> held)
    {
        for (SoftBatch.Entry<SoftDrawEntry> entry : held)
        {
            this.batch.add(entry.spec(), entry.payload());
        }
    }

    public void beginFrame()
    {
        for (SoftBatch.Entry<SoftDrawEntry> entry : this.batch.drain())
        {
            entry.payload().release();
        }

        this.flushing = false;
    }

    /** Removes the queued draws and returns them back to front, marking the flush as running. */
    public List<SoftBatch.Entry<SoftDrawEntry>> beginFlush()
    {
        this.flushing = true;

        return SoftSlices.joined(this.batch.drain());
    }

    public void endFlush()
    {
        this.flushing = false;
    }
}
