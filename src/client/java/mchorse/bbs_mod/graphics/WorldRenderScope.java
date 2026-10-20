package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSRendering;

import net.minecraft.client.Minecraft;

public final class WorldRenderScope implements AutoCloseable
{
    private final RenderPassState state = new RenderPassState();

    public WorldRenderScope()
    {
        OffscreenTarget offscreen = OffscreenTarget.current();

        if (offscreen != null)
        {
            offscreen.bind();
        }
        else if (!BBSRendering.isIrisShadersEnabled() && !BBSRendering.isRenderingOffscreen())
        {
            Framebuffer.bindMinecraft(Minecraft.getInstance().gameRenderer.mainRenderTarget());
        }
    }

    @Override
    public void close()
    {
        this.state.close();
    }
}
