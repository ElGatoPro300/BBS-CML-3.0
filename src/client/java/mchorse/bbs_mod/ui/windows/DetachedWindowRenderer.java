package mchorse.bbs_mod.ui.windows;

import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.window.WindowUiRenderer;
import mchorse.bbs_mod.utils.window.WindowViewport;

import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.TextureTarget;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Render BBS on the main context; only framebuffer presentation uses the window's context.
 */
public final class DetachedWindowRenderer implements AutoCloseable
{
    private final DetachedWindow window;
    private final DetachedWindowPresenter presenter;
    private TextureTarget framebuffer;
    private long nextFrame;
    private long frames;

    DetachedWindowRenderer(DetachedWindow window)
    {
        this.window = window;
        this.presenter = new DetachedWindowPresenter(window.getSurface());
    }

    public TextureTarget getFramebuffer()
    {
        return this.framebuffer;
    }

    public long getFrames()
    {
        return this.frames;
    }

    public void render()
    {
        long now = System.nanoTime();

        if (now < this.nextFrame || !this.presenter.canPublish())
        {
            return;
        }

        WindowViewport viewport = this.window.getViewport();

        try (WindowRenderState state = new WindowRenderState())
        {
            if (this.framebuffer == null)
            {
                this.framebuffer = RenderBackend.framebuffer(viewport.pixelWidth(), viewport.pixelHeight());
            }
            else if (this.framebuffer.width != viewport.pixelWidth() || this.framebuffer.height != viewport.pixelHeight())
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

            if (GlState.isOpenGl())
            {
                Framebuffer.bindMinecraft(this.framebuffer);
                int fbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
                this.presenter.publish(fbo, viewport.pixelWidth(), viewport.pixelHeight());
            }
            else
            {
                this.presenter.publish(this.framebuffer.getColorTextureView(), viewport.pixelWidth(), viewport.pixelHeight());
            }
        }

        this.nextFrame = now + 1000000000L / 60L;
        this.frames++;
    }

    @Override
    public void close()
    {
        try (WindowRenderState state = new WindowRenderState())
        {
            this.presenter.close();
            if (this.framebuffer != null)
            {
                this.framebuffer.destroyBuffers();
                this.framebuffer = null;
            }
        }
    }
}
