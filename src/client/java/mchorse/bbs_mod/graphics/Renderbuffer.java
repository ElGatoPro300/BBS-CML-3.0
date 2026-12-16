package mchorse.bbs_mod.graphics;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import org.lwjgl.opengl.GL30;

public class Renderbuffer
{
    private static final int DEPTH_USAGE = GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_COPY_DST;

    public int id;
    public final int target;
    public final int storage;

    private GpuTexture gpuTexture;
    private GpuTextureView gpuTextureView;
    private int width;
    private int height;

    public Renderbuffer()
    {
        this(GL30.GL_DEPTH_STENCIL_ATTACHMENT, GL30.GL_DEPTH24_STENCIL8);
    }

    public Renderbuffer(int target, int storage)
    {
        this.id = GlState.isOpenGl() ? GL30.glGenRenderbuffers() : 0;
        this.target = target;
        this.storage = storage;
    }

    public GpuTexture getGpuTexture()
    {
        return this.gpuTexture;
    }

    public GpuTextureView getGpuTextureView()
    {
        return this.gpuTextureView;
    }

    public void bind()
    {
        if (GlState.isOpenGl())
        {
            GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, this.id);
        }
    }

    public void unbind()
    {
        if (GlState.isOpenGl())
        {
            GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, 0);
        }
    }

    public void delete()
    {
        if (this.gpuTextureView != null)
        {
            if (!this.gpuTextureView.isClosed())
            {
                this.gpuTextureView.close();
            }

            this.gpuTextureView = null;
        }

        if (this.gpuTexture != null)
        {
            if (!this.gpuTexture.isClosed())
            {
                this.gpuTexture.close();
            }

            this.gpuTexture = null;
        }

        if (GlState.isOpenGl() && this.id >= 0)
        {
            GL30.glDeleteRenderbuffers(this.id);
        }

        this.id = -1;
    }

    public void resize(int width, int height)
    {
        int safeW = Math.max(1, width);
        int safeH = Math.max(1, height);

        if (GlState.isOpenGl())
        {
            this.bind();
            GL30.glRenderbufferStorage(GL30.GL_RENDERBUFFER, this.storage, safeW, safeH);
            this.unbind();

            return;
        }

        if (this.gpuTexture != null && !this.gpuTexture.isClosed() && this.width == safeW && this.height == safeH)
        {
            return;
        }

        if (this.gpuTextureView != null && !this.gpuTextureView.isClosed())
        {
            this.gpuTextureView.close();
        }

        if (this.gpuTexture != null && !this.gpuTexture.isClosed())
        {
            this.gpuTexture.close();
        }

        GpuDevice device = RenderSystem.tryGetDevice();

        if (device == null)
        {
            return;
        }

        /* RenderPearl depth passes use D32_FLOAT for reverse-Z precision and universal Vulkan driver support. */
        GpuFormat format = GpuFormat.D32_FLOAT;

        this.gpuTexture = device.createTexture("bbs_renderbuffer", DEPTH_USAGE, format, safeW, safeH, 1, 1);
        this.gpuTextureView = device.createTextureView(this.gpuTexture);
        this.width = safeW;
        this.height = safeH;
    }
}
