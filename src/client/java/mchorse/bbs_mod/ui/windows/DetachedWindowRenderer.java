package mchorse.bbs_mod.ui.windows;

import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.window.NativeWindowSurface;
import mchorse.bbs_mod.graphics.window.WindowUiRenderer;
import mchorse.bbs_mod.utils.window.WindowViewport;

import net.minecraft.client.gl.SimpleFramebuffer;

import org.joml.Matrix4f;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL32;

/**
 * Render BBS on the main context; only framebuffer presentation uses the window's context.
 */
public final class DetachedWindowRenderer implements AutoCloseable
{
    private final DetachedWindow window;
    private SimpleFramebuffer framebuffer;
    private int presentationFramebuffer;
    private long frames;

    DetachedWindowRenderer(DetachedWindow window)
    {
        this.window = window;
    }

    public SimpleFramebuffer getFramebuffer()
    {
        return this.framebuffer;
    }

    public long getFrames()
    {
        return this.frames;
    }

    public void render()
    {
        WindowViewport viewport = this.window.getViewport();

        try (WindowRenderState state = new WindowRenderState())
        {
            if (this.framebuffer == null)
            {
                this.framebuffer = RenderBackend.framebuffer(viewport.pixelWidth(), viewport.pixelHeight());
            }
            else if (this.framebuffer.textureWidth != viewport.pixelWidth() || this.framebuffer.textureHeight != viewport.pixelHeight())
            {
                RenderBackend.resize(this.framebuffer, viewport.pixelWidth(), viewport.pixelHeight());
            }

            RenderBackend.disableScissor();
            RenderBackend.clear(this.framebuffer, 0.08F, 0.08F, 0.1F, 1F);
            RenderBackend.bindFramebuffer(this.framebuffer);
            RenderBackend.projection(RenderBackend.orthographic(viewport.width(), viewport.height()), true);
            RenderBackend.modelView(new Matrix4f().translation(0F, 0F, -2000F));
            RenderBackend.applyModelView();
            RenderBackend.disableCull();
            RenderBackend.disableDepthTest();
            RenderBackend.enableBlend();
            RenderBackend.defaultBlendFunc();
            RenderBackend.setShaderColor(1F, 1F, 1F, 1F);

            WindowUiRenderer.render(this.window.getMenu(), viewport, this.framebuffer);
            GL11.glFlush();
        }

        this.present(viewport);
        this.frames++;
    }

    private void present(WindowViewport viewport)
    {
        long ready = GL32.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
        long presented = 0L;

        GL11.glFlush();

        try (NativeWindowSurface.Scope scope = this.window.getSurface().activate())
        {
            GL32.glWaitSync(ready, 0, GL32.GL_TIMEOUT_IGNORED);

            if (this.presentationFramebuffer == 0)
            {
                this.presentationFramebuffer = GL30.glGenFramebuffers();
            }

            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, this.presentationFramebuffer);
            GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                GL11.GL_TEXTURE_2D, RenderBackend.colorTexture(this.framebuffer), 0);

            if (GL30.glCheckFramebufferStatus(GL30.GL_READ_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE)
            {
                throw new IllegalStateException("Shared presentation framebuffer is incomplete");
            }

            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, 0);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL30.glBlitFramebuffer(0, 0, viewport.pixelWidth(), viewport.pixelHeight(),
                0, 0, viewport.pixelWidth(), viewport.pixelHeight(), GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
            presented = GL32.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
            GL11.glFlush();
            this.window.getSurface().swap();
        }
        finally
        {
            if (presented != 0L)
            {
                GL32.glWaitSync(presented, 0, GL32.GL_TIMEOUT_IGNORED);
                GL32.glDeleteSync(presented);
            }

            GL32.glDeleteSync(ready);
        }
    }

    @Override
    public void close()
    {
        try (NativeWindowSurface.Scope scope = this.window.getSurface().activate())
        {
            if (this.presentationFramebuffer != 0)
            {
                GL30.glDeleteFramebuffers(this.presentationFramebuffer);
                this.presentationFramebuffer = 0;
            }
        }
        finally
        {
            if (this.framebuffer != null)
            {
                try (WindowRenderState state = new WindowRenderState())
                {
                    this.framebuffer.delete();
                }
                finally
                {
                    this.framebuffer = null;
                }
            }
        }
    }
}
