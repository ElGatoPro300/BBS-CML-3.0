package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSRendering;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlBackend;
import net.minecraft.client.texture.GlTexture;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL30;

public final class WorldRenderScope implements AutoCloseable
{
    private final RenderPassState state = new RenderPassState();

    public WorldRenderScope()
    {
        if (!BBSRendering.isRenderingOffscreen() && RenderSystem.outputColorTextureOverride != null)
        {
            GlTexture color = (GlTexture) RenderSystem.outputColorTextureOverride.texture();
            GlBackend backend = (GlBackend) RenderSystem.getDevice();
            int target = color.getOrCreateFramebuffer(backend.getBufferManager(),
                RenderSystem.outputDepthTextureOverride == null ? null : RenderSystem.outputDepthTextureOverride.texture());
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, target);
            GlStateManager._viewport(0, 0, color.getWidth(0), color.getHeight(0));
            if (RenderSystem.getScissorStateForRenderTypeDraws().isEnabled())
            {
                GlStateManager._enableScissorTest();
                GlStateManager._scissorBox(RenderSystem.getScissorStateForRenderTypeDraws().getX(),
                    RenderSystem.getScissorStateForRenderTypeDraws().getY(),
                    RenderSystem.getScissorStateForRenderTypeDraws().getWidth(),
                    RenderSystem.getScissorStateForRenderTypeDraws().getHeight());
            }
            else
            {
                GlStateManager._disableScissorTest();
            }
        }
        else if (!BBSRendering.isIrisShadersEnabled() && !BBSRendering.isRenderingOffscreen())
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
