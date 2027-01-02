package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.mixin.client.GpuDeviceAccessor;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.opengl.FrameBufferAttachment;
import com.mojang.blaze3d.opengl.GlDevice;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL30;

import java.util.List;

public final class WorldRenderScope implements AutoCloseable
{
    private final RenderPassState state = new RenderPassState();

    public WorldRenderScope()
    {
        if (!BBSRendering.isRenderingIsolatedContent() && RenderSystem.outputColorTextureOverride != null)
        {
            GlTexture color = (GlTexture) RenderSystem.outputColorTextureOverride.texture();
            GlDevice backend = (GlDevice) ((GpuDeviceAccessor) RenderSystem.getDevice()).bbs$getBackend();
            int target = backend.frameBufferCache().getFbo(backend.directStateAccess(),
                List.of((FrameBufferAttachment) color),
                RenderSystem.outputDepthTextureOverride == null ? null : (FrameBufferAttachment) RenderSystem.outputDepthTextureOverride.texture());
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, target);
            GlStateManager._viewport(0, 0, color.getWidth(0), color.getHeight(0));
            if (RenderSystem.getScissorStateForRenderTypeDraws().enabled())
            {
                GlStateManager._enableScissorTest();
                GlStateManager._scissorBox(RenderSystem.getScissorStateForRenderTypeDraws().x(),
                    RenderSystem.getScissorStateForRenderTypeDraws().y(),
                    RenderSystem.getScissorStateForRenderTypeDraws().width(),
                    RenderSystem.getScissorStateForRenderTypeDraws().height());
            }
            else
            {
                GlStateManager._disableScissorTest();
            }
        }
        else if (!BBSRendering.isIrisShadersEnabled() && !BBSRendering.isRenderingIsolatedContent())
        {
            Framebuffer.bindMinecraft(Minecraft.getInstance().getMainRenderTarget());
        }

        /* The draws of the mod take these from whatever drew last, and without terrain that may be something that writes no depth */
        GlState.enableDepthTest();
        GlState.writeDepth(true);
        GlState.colorMask(true, true, true, true);
        DepthConvention.depthCloserOrEqual();
    }

    @Override
    public void close()
    {
        this.state.close();
    }
}
