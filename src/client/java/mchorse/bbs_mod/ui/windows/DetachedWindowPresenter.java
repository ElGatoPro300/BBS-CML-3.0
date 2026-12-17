package mchorse.bbs_mod.ui.windows;

import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.window.NativeWindowSurface;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuSurface;
import com.mojang.renderpearl.api.device.SurfaceException;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL32;

import java.util.Optional;

/** Owns the presentation context; the client only publishes bounded, fenced texture copies. */
final class DetachedWindowPresenter implements AutoCloseable
{
    private static final int BUFFER_COUNT = 3;

    private static final class Frame
    {
        private int texture;
        private int framebuffer;
        private int width;
        private int height;
        private long ready;
        private long consumed;
        private long sequence;
        private boolean queued;
        private boolean reading;
    }

    private final NativeWindowSurface surface;
    private final GpuSurface gpuSurface;
    private final Frame[] frames;
    private final Thread thread;
    private volatile Throwable failure;
    private boolean stopping;
    private boolean started;
    private boolean reconfigureSurface;
    private long sequence;

    DetachedWindowPresenter(NativeWindowSurface surface)
    {
        this.surface = surface;
        this.gpuSurface = surface.gpuSurface();

        if (this.gpuSurface != null)
        {
            this.frames = new Frame[0];
            this.thread = null;
            return;
        }

        this.frames = new Frame[BUFFER_COUNT];
        this.thread = new Thread(this::run, "BBS window presentation " + surface.handle());
        this.thread.setDaemon(true);

        for (int i = 0; i < this.frames.length; i++)
        {
            this.frames[i] = new Frame();
        }
    }

    synchronized boolean canPublish()
    {
        if (this.gpuSurface != null)
        {
            return !this.stopping && !this.surface.minimized() && !this.surface.shouldClose();
        }

        this.checkFailure();
        return !this.stopping && this.available() != null;
    }

    /** Presents directly onto the secondary window's RenderPearl swapchain on the render thread. */
    void publish(GpuTextureView source, int width, int height)
    {
        if (this.stopping || this.gpuSurface == null || source == null || width <= 0 || height <= 0
            || this.surface.minimized() || this.surface.shouldClose())
        {
            return;
        }

        try
        {
            GpuSurface.PresentMode mode = GpuSurface.PresentMode.getSupportedVsyncMode(
                this.gpuSurface.supportedPresentModes(), false);
            GpuSurface.Configuration desired = new GpuSurface.Configuration(width, height, mode);
            Optional<GpuSurface.Configuration> current = this.gpuSurface.currentConfiguration();
            boolean needsConfigure = this.reconfigureSurface
                || current.isEmpty()
                || !current.get().equals(desired)
                || this.gpuSurface.isSuboptimal();

            if (needsConfigure && !this.gpuSurface.isAcquired())
            {
                this.gpuSurface.configure(desired);
                this.reconfigureSurface = false;
            }

            if (!this.gpuSurface.isAcquired())
            {
                this.gpuSurface.acquireNextTexture();
            }

            this.gpuSurface.blitFromTexture(RenderSystem.getDevice().createCommandEncoder(), source);
            this.gpuSurface.present();
        }
        catch (SurfaceException error)
        {
            /* Resize or minimize raced with acquire/configure; reconfigure cleanly on the next frame. */
            this.reconfigureSurface = true;
        }
    }

    /** Called inside the client's graphics scope. Never waits for the presentation thread. */
    synchronized void publish(int source, int width, int height)
    {
        if (!GlState.isOpenGl() || this.gpuSurface != null)
        {
            return;
        }

        this.checkFailure();
        Frame frame = this.available();

        if (this.stopping || frame == null)
        {
            return;
        }

        this.allocate(frame, width, height);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, source);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, frame.framebuffer);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        frame.ready = GL32.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
        GL11.glFlush();
        frame.sequence = ++this.sequence;
        frame.queued = true;

        if (!this.started)
        {
            this.started = true;
            this.thread.start();
        }

        this.notifyAll();
    }

    private void checkFailure()
    {
        if (this.failure != null)
        {
            throw new IllegalStateException("Detached presentation failed", this.failure);
        }
    }

    private Frame available()
    {
        for (Frame frame : this.frames)
        {
            if (frame.queued || frame.reading)
            {
                continue;
            }

            if (frame.consumed != 0L)
            {
                int status = GL32.glClientWaitSync(frame.consumed, 0, 0L);

                if (status == GL32.GL_TIMEOUT_EXPIRED)
                {
                    continue;
                }

                if (status == GL32.GL_WAIT_FAILED)
                {
                    throw new IllegalStateException("Detached presentation fence failed");
                }

                GL32.glDeleteSync(frame.consumed);
                frame.consumed = 0L;
            }

            return frame;
        }

        return null;
    }

    private void allocate(Frame frame, int width, int height)
    {
        if (frame.texture != 0 && frame.width == width && frame.height == height)
        {
            return;
        }

        this.delete(frame);
        frame.texture = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, frame.texture);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, 0L);
        frame.framebuffer = GL30.glGenFramebuffers();
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, frame.framebuffer);
        GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, frame.texture, 0);

        if (GL30.glCheckFramebufferStatus(GL30.GL_DRAW_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE)
        {
            throw new IllegalStateException("Detached copy framebuffer is incomplete");
        }

        frame.width = width;
        frame.height = height;
    }

    private synchronized Frame next() throws InterruptedException
    {
        while (!this.stopping)
        {
            Frame latest = null;

            for (Frame frame : this.frames)
            {
                if (frame.queued && (latest == null || frame.sequence > latest.sequence))
                {
                    latest = frame;
                }
            }

            if (latest != null)
            {
                for (Frame frame : this.frames)
                {
                    if (frame.queued && frame != latest)
                    {
                        GL32.glDeleteSync(frame.ready);
                        frame.ready = 0L;
                        frame.queued = false;
                    }
                }

                latest.queued = false;
                latest.reading = true;
                return latest;
            }

            this.wait();
        }

        return null;
    }

    private void run()
    {
        try (NativeWindowSurface.Scope scope = this.surface.activate())
        {
            int framebuffer = GL30.glGenFramebuffers();

            try
            {
                Frame frame;

                while ((frame = this.next()) != null)
                {
                    GL32.glWaitSync(frame.ready, 0, GL32.GL_TIMEOUT_IGNORED);
                    GL32.glDeleteSync(frame.ready);
                    frame.ready = 0L;
                    GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, framebuffer);
                    GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, frame.texture, 0);

                    if (GL30.glCheckFramebufferStatus(GL30.GL_READ_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE)
                    {
                        throw new IllegalStateException("Shared presentation framebuffer is incomplete");
                    }

                    GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, 0);
                    GL11.glDisable(GL11.GL_SCISSOR_TEST);
                    GL30.glBlitFramebuffer(0, 0, frame.width, frame.height, 0, 0, frame.width, frame.height,
                        GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
                    long consumed = GL32.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
                    GL11.glFlush();

                    synchronized (this)
                    {
                        frame.consumed = consumed;
                        frame.reading = false;
                    }

                    this.surface.swap();
                }
            }
            finally
            {
                /* Closing is allowed to wait, but the client's render loop never does. */
                GL11.glFinish();
                GL30.glDeleteFramebuffers(framebuffer);
            }
        }
        catch (InterruptedException interrupted)
        {
            Thread.currentThread().interrupt();
        }
        catch (Throwable error)
        {
            this.failure = error;
        }
    }

    @Override
    public void close()
    {
        synchronized (this)
        {
            this.stopping = true;
            this.notifyAll();
        }

        if (this.gpuSurface != null || this.thread == null)
        {
            return;
        }

        boolean interrupted = false;

        while (this.thread.isAlive())
        {
            try
            {
                this.thread.join();
            }
            catch (InterruptedException error)
            {
                interrupted = true;
            }
        }

        for (Frame frame : this.frames)
        {
            this.delete(frame);
        }

        if (interrupted)
        {
            Thread.currentThread().interrupt();
        }
    }

    private void delete(Frame frame)
    {
        if (frame.ready != 0L) GL32.glDeleteSync(frame.ready);
        if (frame.consumed != 0L) GL32.glDeleteSync(frame.consumed);
        if (frame.framebuffer != 0) GL30.glDeleteFramebuffers(frame.framebuffer);
        if (frame.texture != 0) GL11.glDeleteTextures(frame.texture);
        frame.ready = 0L;
        frame.consumed = 0L;
        frame.framebuffer = 0;
        frame.texture = 0;
    }
}
