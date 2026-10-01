package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSRendering;

import net.minecraft.client.MinecraftClient;

public final class WorldRenderScope implements AutoCloseable
{
    private final RenderPassState state = new RenderPassState();

    public WorldRenderScope()
    {
        if (!BBSRendering.isIrisShadersEnabled())
        {
            Framebuffer.bindMinecraft(MinecraftClient.getInstance().getFramebuffer());
        }
    }

    @Override
    public void close()
    {
        this.state.close();
    }
}
