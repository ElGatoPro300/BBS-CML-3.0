package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.graphics.texture.Texture;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureHandle;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.ScissorState;

/** Restores the state of the draws and Minecraft's render system after a scoped offscreen pass. */
public final class RenderPassState implements AutoCloseable
{
    private final GpuBufferSlice projection = RenderSystem.getProjectionMatrixBuffer();
    private final ProjectionType projectionType = RenderSystem.getProjectionType();
    private final GpuBufferSlice lights = RenderSystem.getShaderLights();
    private final GpuBufferSlice fog = RenderSystem.getShaderFog();
    private final Framebuffer savedFramebuffer = Framebuffer.current();
    private final RenderTarget savedMinecraftTarget = Framebuffer.currentMinecraft();
    private final boolean savedCull = GlState.isCullEnabled();
    private final boolean savedScissor = GlState.isScissorEnabled();
    private final boolean hasSavedViewport = GlState.hasViewport();
    private final Boolean savedPolygonOffsetEnabled = GlState.getPolygonOffsetEnabled();
    private final float savedPolygonOffsetFactor = GlState.getPolygonOffsetFactor();
    private final float savedPolygonOffsetUnits = GlState.getPolygonOffsetUnits();
    private final Boolean savedBlendEnabled = GlState.getBlendEnabledOverride();
    private final BlendFunction savedBlendFunction = GlState.getBlendFunctionOverride();
    private final GlState.WriteScope savedWrites = GlState.overrideWrites(GlState.getDepthWriteOverride(), GlState.getColorWriteOverride());
    private final TextureHandle[] savedBoundTextures = new TextureHandle[8];
    public final int draw = 0;
    public final int[] viewport = new int[4];
    private final int[] scissorBox = new int[4];

    private final Depth depth = new Depth();
    private final ScissorState layerScissorState = new ScissorState(RenderTypeDrawScissor.get());
    private final boolean layerScissor = this.layerScissorState.enabled();
    private final int[] layerScissorBox = {
        this.layerScissorState.x(),
        this.layerScissorState.y(),
        this.layerScissorState.width(),
        this.layerScissorState.height()
    };

    public RenderPassState()
    {
        this(false);
    }

    /** @param shaderPack whether to preserve the pack's texture units and per-buffer color state */
    public RenderPassState(boolean shaderPack)
    {
        for (int i = 0; i < this.savedBoundTextures.length; i++)
        {
            this.savedBoundTextures[i] = ShaderDrawScope.getBoundTexture(i);
        }

        this.captureTrackedViewportAndScissor();
    }

    public void prepareMask(int width, int height)
    {
        GlState.viewport(0, 0, width, height);
        this.depth.prepare();
        GlState.depthMask(true);
        GlState.colorMask(true, true, true, true);
        GlState.disableBlend();
        GlState.disablePolygonOffset();

        if (this.savedScissor)
        {
            GlState._enableScissorTest();
            GlState._scissorBox(this.scissorBox[0] - this.viewport[0], this.scissorBox[1] - this.viewport[1], this.scissorBox[2], this.scissorBox[3]);
        }
    }

    @Override
    public void close()
    {
        if (this.layerScissor)
        {
            RenderTypeDrawScissor.enable(this.layerScissorBox[0], this.layerScissorBox[1], this.layerScissorBox[2], this.layerScissorBox[3]);
        }
        else
        {
            RenderTypeDrawScissor.disable();
        }
        this.restore();
    }

    public void restore()
    {
        RenderSystem.setProjectionMatrix(this.projection, this.projectionType);
        RenderSystem.setShaderLights(this.lights);
        RenderSystem.setShaderFog(this.fog);
        Framebuffer.restoreBinding(this.savedFramebuffer, this.savedMinecraftTarget);

        this.restoreViewport();
        this.depth.close();
        this.savedWrites.close();
        GlState.setPolygonOffsetEnabled(this.savedPolygonOffsetEnabled);
        GlState.setPolygonOffsetValues(this.savedPolygonOffsetFactor, this.savedPolygonOffsetUnits);
        GlState.setBlendEnabledOverride(this.savedBlendEnabled);
        GlState.setBlendFunctionOverride(this.savedBlendFunction);

        if (this.savedCull)
        {
            GlState.enableCull();
        }
        else
        {
            GlState.disableCull();
        }

        for (int i = 0; i < this.savedBoundTextures.length; i++)
        {
            ShaderDrawScope.setBoundTexture(i, this.savedBoundTextures[i]);
        }
    }

    public void restoreTarget()
    {
        Framebuffer.restoreBinding(this.savedFramebuffer, this.savedMinecraftTarget);
    }

    public void restoreViewport()
    {
        if (this.hasSavedViewport)
        {
            GlState.viewport(this.viewport[0], this.viewport[1], this.viewport[2], this.viewport[3]);
        }
        else
        {
            GlState.resetViewport();
        }

        if (this.savedScissor)
        {
            GlState._enableScissorTest();
            GlState._scissorBox(this.scissorBox[0], this.scissorBox[1], this.scissorBox[2], this.scissorBox[3]);
        }
        else
        {
            GlState._disableScissorTest();
        }
    }

    private void captureTrackedViewportAndScissor()
    {
        int[] scissor = GlState.getScissorBox();

        System.arraycopy(scissor, 0, this.scissorBox, 0, 4);

        if (this.hasSavedViewport)
        {
            int[] tracked = GlState.getViewport();

            System.arraycopy(tracked, 0, this.viewport, 0, 4);

            return;
        }

        if (this.savedFramebuffer != null && !this.savedFramebuffer.textures.isEmpty())
        {
            Texture main = this.savedFramebuffer.getMainTexture();

            this.viewport[2] = main.width;
            this.viewport[3] = main.height;

            return;
        }

        OffscreenTarget offscreen = OffscreenTarget.current();

        if (offscreen != null && offscreen.color() != null)
        {
            this.viewport[2] = offscreen.color().getWidth(0);
            this.viewport[3] = offscreen.color().getHeight(0);

            return;
        }

        RenderTarget mcTarget = this.savedMinecraftTarget;

        if (mcTarget == null && Minecraft.getInstance().gameRenderer != null)
        {
            mcTarget = Minecraft.getInstance().getMainRenderTarget();
        }

        if (mcTarget != null)
        {
            this.viewport[2] = mcTarget.width;
            this.viewport[3] = mcTarget.height;
        }
    }

    /** Lightweight depth scope for on-screen previews, without texture or buffer queries. */
    public static final class Depth implements AutoCloseable
    {
        private final Boolean savedDepthTest = GlState.getDepthTestOverride();
        private final CompareOp savedDepthFunc = GlState.getDepthFuncOverride();

        public void prepare()
        {
            GlState.enableDepthTest();
            DepthConvention.depthCloserOrEqual();
        }

        @Override
        public void close()
        {
            GlState.setDepthTestOverride(this.savedDepthTest);
            GlState.setDepthFuncOverride(this.savedDepthFunc);
        }
    }
}
