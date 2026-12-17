package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSRendering;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.pipeline.RenderTarget;

public final class WorldRenderScope implements AutoCloseable
{
    private final RenderPassState state = new RenderPassState();

    public WorldRenderScope()
    {
        OffscreenTarget offscreen = OffscreenTarget.current();

        if (!BBSRendering.isRenderingIsolatedContent() && offscreen != null)
        {
            offscreen.bind();
        }
        else if (!BBSRendering.isIrisShadersEnabled() && !BBSRendering.isRenderingIsolatedContent())
        {
            RenderTarget active = Framebuffer.currentMinecraft();

            if (active == null)
            {
                Framebuffer.bindMinecraft(Minecraft.getInstance().gameRenderer.mainRenderTarget());
            }
        }
    }

    @Override
    public void close()
    {
        this.state.close();
    }
}
