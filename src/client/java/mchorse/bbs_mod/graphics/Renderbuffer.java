package mchorse.bbs_mod.graphics;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;

public class Renderbuffer
{
    private static final int DEPTH_USAGE = GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_COPY_DST;

    public int id;

    private GpuTexture gpuTexture;
    private GpuTextureView gpuTextureView;
    private int width;
    private int height;

    public GpuTexture getGpuTexture()
    {
        return this.gpuTexture;
    }

    public GpuTextureView getGpuTextureView()
    {
        return this.gpuTextureView;
    }

    public void bind()
    {}

    public void unbind()
    {}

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

        this.id = -1;
    }

    public void resize(int width, int height)
    {
        int safeW = Math.max(1, width);
        int safeH = Math.max(1, height);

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
        this.gpuTexture = device.createTexture("bbs_renderbuffer", DEPTH_USAGE, GpuFormat.D32_FLOAT, safeW, safeH, 1, 1);
        this.gpuTextureView = device.createTextureView(this.gpuTexture);
        this.width = safeW;
        this.height = safeH;
    }
}
