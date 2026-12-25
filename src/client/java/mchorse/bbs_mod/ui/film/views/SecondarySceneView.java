package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.graphics.window.SceneContext;
import mchorse.bbs_mod.utils.window.SceneViewBudget;

import net.minecraft.client.gl.SimpleFramebuffer;

import java.util.function.Consumer;

/**
 * A scene view lease. Its image remains on the GPU and is reused until the next refresh.
 */
public final class SecondarySceneView implements AutoCloseable
{
    public enum Status
    {
        IDLE, READY, RECORDING_SUSPENDED, FAILED, CLOSED
    }

    final SecondarySceneRenderer owner;
    final Position pose = new Position();
    SceneShaderPipeline shaders;
    final SceneViewBudget budget = new SceneViewBudget();
    Consumer<SceneContext> scene;
    Consumer<SceneContext> overlay;
    SceneViewContext frame;
    SimpleFramebuffer framebuffer;
    long requestedAt;
    int width = 640;
    int height = 360;
    int fps = 30;
    /** How close things are drawn. */
    float near = FlatView.NEAR;
    private Status status = Status.IDLE;
    private long frames;
    private long renderNanos;

    SecondarySceneView(SecondarySceneRenderer owner)
    {
        this.owner = owner;
    }

    public void requestFrame(Position pose, int width, int height, int fps, Consumer<SceneContext> scene)
    {
        if (this.status == Status.CLOSED || this.status == Status.FAILED)
        {
            return;
        }

        this.pose.set(pose);
        this.width = Math.max(160, Math.min(1280, width));
        this.height = Math.max(90, Math.min(1280, height));
        this.fps = Math.max(1, Math.min(60, fps));
        this.scene = scene;
        this.requestedAt = System.nanoTime();
    }

    public void suspend()
    {
        this.requestedAt = 0L;
    }

    public SimpleFramebuffer getLastImage()
    {
        return this.status == Status.READY ? this.framebuffer : null;
    }

    public Status getStatus()
    {
        return this.status;
    }

    public long getFrames()
    {
        return this.frames;
    }

    public long getRenderNanos()
    {
        return this.renderNanos;
    }

    void setStatus(Status status)
    {
        this.status = status;
    }

    void completed(long now, long duration)
    {
        this.budget.completed(now);
        this.renderNanos = duration;
        this.frames++;
        this.status = Status.READY;
    }

    @Override
    public void close()
    {
        if (this.status == Status.CLOSED)
        {
            return;
        }

        this.owner.release(this);

        if (this.shaders != null)
        {
            this.shaders.close();
            this.shaders = null;
        }

        if (this.framebuffer != null)
        {
            this.framebuffer.delete();
            this.framebuffer = null;
        }

        this.scene = null;
        this.overlay = null;
        this.frame = null;
        this.status = Status.CLOSED;
    }
}
