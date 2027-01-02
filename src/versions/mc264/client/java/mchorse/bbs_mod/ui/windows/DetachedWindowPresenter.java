package mchorse.bbs_mod.ui.windows;

import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.window.NativeWindowSurface;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.renderpearl.api.device.GpuSurface;
import com.mojang.renderpearl.api.device.SurfaceException;

import java.util.Optional;

/** Presents detached window frames directly onto a RenderPearl {@link GpuSurface} swapchain. */
final class DetachedWindowPresenter implements AutoCloseable
{
    private final NativeWindowSurface surface;
    private final GpuSurface gpuSurface;
    private boolean stopping;
    private boolean reconfigureSurface;

    DetachedWindowPresenter(NativeWindowSurface surface)
    {
        this.surface = surface;
        this.gpuSurface = surface.gpuSurface();
    }

    boolean canPublish()
    {
        return !this.stopping && this.gpuSurface != null && !this.surface.minimized() && !this.surface.shouldClose();
    }

    void publish(int source, int width, int height)
    {
        Texture texture = GpuTextureRegistry.get(source);

        this.publish(texture == null ? null : texture.textureView(), width, height);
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

    @Override
    public void close()
    {
        this.stopping = true;
    }
}
