package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.mixin.client.GlCommandEncoderAccessor;
import mchorse.bbs_mod.mixin.client.GpuDeviceAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureHandle;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.backend.api.GpuDeviceBackend;
import com.mojang.renderpearl.backend.opengl.GlDevice;
import com.mojang.renderpearl.util.ScissorState;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.ARBDrawBuffersBlend;
import org.lwjgl.opengl.EXTBlendColor;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GL40;

import java.nio.ByteBuffer;

/** Restores Minecraft's cached state and OpenGL bindings (when on OpenGL) after a scoped offscreen pass. */
public final class RenderPassState implements AutoCloseable
{
    private final boolean openGl = GlState.isOpenGl();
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
    private final RenderPipeline savedLastPipeline = this.openGl ? null : BBSShaders.getLastRequestedPipeline();
    private final TextureHandle[] savedBoundTextures = new TextureHandle[8];
    public final int draw = this.openGl ? GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) : 0;
    public final int read = this.openGl ? GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING) : 0;
    public final int[] viewport = new int[4];
    private final int[] scissorBox = new int[4];
    private final int activeTexture = this.openGl ? Math.max(GL13.GL_TEXTURE0, GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE)) : GL13.GL_TEXTURE0;
    private final int[] textures;
    private final int[] samplers;

    private final Depth depth = new Depth();
    private final boolean blend = this.openGl && GL11.glIsEnabled(GL11.GL_BLEND);
    private final boolean cull = this.openGl && GL11.glIsEnabled(GL11.GL_CULL_FACE);
    private final ScissorState layerScissorState = new ScissorState(RenderTypeDrawScissor.get());
    private final boolean layerScissor = this.layerScissorState.enabled();
    private final int[] layerScissorBox = {
        this.layerScissorState.x(),
        this.layerScissorState.y(),
        this.layerScissorState.width(),
        this.layerScissorState.height()
    };
    private final boolean scissor = this.openGl && GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
    private final boolean stencil = this.openGl && GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
    private final boolean polygonOffset = this.openGl && GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_FILL);
    private final boolean srgb = this.openGl && GL11.glIsEnabled(GL30.GL_FRAMEBUFFER_SRGB);
    private final boolean dither = this.openGl && GL11.glIsEnabled(GL11.GL_DITHER);
    private final int srcRgb = this.openGl ? GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB) : 0;
    private final int dstRgb = this.openGl ? GL11.glGetInteger(GL14.GL_BLEND_DST_RGB) : 0;
    private final int srcAlpha = this.openGl ? GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA) : 0;
    private final int dstAlpha = this.openGl ? GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA) : 0;
    private final int equationRgb = this.openGl ? GL11.glGetInteger(GL20.GL_BLEND_EQUATION_RGB) : 0;
    private final int equationAlpha = this.openGl ? GL11.glGetInteger(GL20.GL_BLEND_EQUATION_ALPHA) : 0;
    private final int vao = this.openGl ? GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING) : 0;
    private final int arrayBuffer = this.openGl ? GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING) : 0;
    private final int program = this.openGl ? GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) : 0;
    private final boolean[] colorMask = new boolean[4];
    private final ColorBuffers colorBuffers;

    /**
     * The OpenGL command encoder caches the last pipeline independently of GlStateManager,
     * and skips re-applying depth, blend and bias state when the next draw uses the same pipeline.
     */
    public static void invalidateEncoderState()
    {
        if (!GlState.isOpenGl())
        {
            return;
        }

        GpuDeviceBackend backend = ((GpuDeviceAccessor) RenderSystem.getDevice()).bbs$getBackend();

        if (backend instanceof GlDevice)
        {
            GlCommandEncoderAccessor encoder = (GlCommandEncoderAccessor) backend.createCommandEncoder();

            encoder.bbs$setCurrentPipeline(null);
        }
    }

    private static void setCapability(int capability, boolean enabled)
    {
        if (enabled)
        {
            GL11.glEnable(capability);
        }
        else
        {
            GL11.glDisable(capability);
        }
    }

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

        if (!this.openGl)
        {
            this.textures = new int[0];
            this.samplers = new int[0];
            this.colorBuffers = null;
            this.captureTrackedViewportAndScissor();

            return;
        }

        int units = shaderPack ? GL11.glGetInteger(GL20.GL_MAX_TEXTURE_IMAGE_UNITS) : 7;
        this.textures = new int[units];
        this.samplers = new int[units];
        this.colorBuffers = shaderPack ? new ColorBuffers() : null;
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, this.viewport);
        GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, this.scissorBox);
        ByteBuffer mask = BufferUtils.createByteBuffer(4);
        GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, mask);

        for (int i = 0; i < 4; i++)
        {
            this.colorMask[i] = mask.get(i) != 0;
        }

        for (int i = 0; i < this.textures.length; i++)
        {
            GlState._activeTexture(GL13.GL_TEXTURE0 + i);
            this.textures[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            this.samplers[i] = GL30.glGetIntegeri(GL33.GL_SAMPLER_BINDING, i);
        }

        GlState._activeTexture(this.activeTexture);
    }

    public void prepareMask(int width, int height)
    {
        if (!this.openGl)
        {
            GlState._viewport(0, 0, width, height);

            if (this.savedScissor)
            {
                GlState._enableScissorTest();
                GlState._scissorBox(this.scissorBox[0] - this.viewport[0], this.scissorBox[1] - this.viewport[1], this.scissorBox[2], this.scissorBox[3]);
            }

            return;
        }

        GlState._viewport(0, 0, width, height);
        GlState._enableDepthTest();
        GlState._depthFunc(DepthConvention.CLOSER_OR_EQUAL);
        GlState._depthMask(true);
        GlState._disableBlend(0);
        BBSRendering.colorMask(true, true, true, true);
        GL11.glDisable(GL11.GL_STENCIL_TEST);
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);

        if (this.scissor)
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

        if (!this.openGl)
        {
            this.restoreViewport();
            this.depth.close();
            GlState.setPolygonOffsetEnabled(this.savedPolygonOffsetEnabled);
            GlState.setPolygonOffsetValues(this.savedPolygonOffsetFactor, this.savedPolygonOffsetUnits);
            GlState.setBlendEnabledOverride(this.savedBlendEnabled);
            GlState.setBlendFunctionOverride(this.savedBlendFunction);

            if (this.savedCull)
            {
                GlState._enableCull();
            }
            else
            {
                GlState._disableCull();
            }

            for (int i = 0; i < this.savedBoundTextures.length; i++)
            {
                ShaderDrawScope.setBoundTexture(i, this.savedBoundTextures[i]);
            }

            BBSShaders.restoreLastRequestedPipeline(this.savedLastPipeline);

            return;
        }

        GlState._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, this.draw);
        GlState._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, this.read);
        invalidateEncoderState();
        this.restoreViewport();
        this.depth.close();
        if (this.blend)
        {
            GlState._enableBlend(0);
        }
        else
        {
            GlState._disableBlend(0);
        }
        if (this.cull)
        {
            GlState._enableCull();
        }
        else
        {
            GlState._disableCull();
        }
        setCapability(GL11.GL_STENCIL_TEST, this.stencil);
        setCapability(GL11.GL_POLYGON_OFFSET_FILL, this.polygonOffset);
        setCapability(GL30.GL_FRAMEBUFFER_SRGB, this.srgb);
        setCapability(GL11.GL_DITHER, this.dither);
        BBSRendering.colorMask(this.colorMask[0], this.colorMask[1], this.colorMask[2], this.colorMask[3]);
        GlState._blendFuncSeparate(this.srcRgb, this.dstRgb, this.srcAlpha, this.dstAlpha);
        GL20.glBlendEquationSeparate(this.equationRgb, this.equationAlpha);
        if (this.colorBuffers != null)
        {
            this.colorBuffers.close();
        }

        for (int i = 0; i < this.textures.length; i++)
        {
            GlState._activeTexture(GL13.GL_TEXTURE0 + i);
            int texture = this.textures[i];
            int sampler = this.samplers[i];

            GlState._bindTexture(texture == 0 || GL11.glIsTexture(texture) ? texture : 0);
            BBSRendering.bindSampler(i, sampler == 0 || GL33.glIsSampler(sampler) ? sampler : 0);
        }

        GlState._activeTexture(this.activeTexture);
        GlState._glUseProgram(this.program);
        GL30.glBindVertexArray(this.vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.arrayBuffer);
        /* Element-buffer bindings belong to their VAO and the engine index-buffer cache. */
    }

    public void restoreTarget()
    {
        Framebuffer.restoreBinding(this.savedFramebuffer, this.savedMinecraftTarget);

        if (this.openGl)
        {
            GlState._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, this.draw);
            GlState._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, this.read);
        }
    }

    public void restoreViewport()
    {
        if (!this.openGl)
        {
            if (this.hasSavedViewport)
            {
                GlState._viewport(this.viewport[0], this.viewport[1], this.viewport[2], this.viewport[3]);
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

            return;
        }

        GlState._viewport(this.viewport[0], this.viewport[1], this.viewport[2], this.viewport[3]);

        if (this.scissor)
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

        OffscreenTarget offscreen = OffscreenTarget.current();

        if (offscreen != null && offscreen.color() != null)
        {
            this.viewport[2] = offscreen.color().getWidth(0);
            this.viewport[3] = offscreen.color().getHeight(0);

            return;
        }

        if (this.savedFramebuffer != null && !this.savedFramebuffer.textures.isEmpty())
        {
            Texture main = this.savedFramebuffer.getMainTexture();

            this.viewport[2] = main.width;
            this.viewport[3] = main.height;

            return;
        }

        RenderTarget mcTarget = this.savedMinecraftTarget;

        if (mcTarget == null && Minecraft.getInstance().gameRenderer != null)
        {
            mcTarget = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        }

        if (mcTarget != null)
        {
            this.viewport[2] = mcTarget.width;
            this.viewport[3] = mcTarget.height;
        }
    }

    /** Indexed color state is context-wide, not owned by the framebuffer bound during the pass. */
    private static final class ColorBuffers implements AutoCloseable
    {
        private final boolean separateBlend = GL.getCapabilities().OpenGL40 || GL.getCapabilities().GL_ARB_draw_buffers_blend;
        private final boolean[] enabled = new boolean[GL11.glGetInteger(GL20.GL_MAX_DRAW_BUFFERS)];
        private final boolean[][] masks = new boolean[this.enabled.length][4];
        private final int[][] factors = new int[this.enabled.length][6];
        private final float[] blendColor = new float[4];

        private ColorBuffers()
        {
            GL11.glGetFloatv(EXTBlendColor.GL_BLEND_COLOR_EXT, this.blendColor);
            ByteBuffer mask = BufferUtils.createByteBuffer(4);

            for (int i = 0; i < this.enabled.length; i++)
            {
                this.enabled[i] = GL30.glIsEnabledi(GL11.GL_BLEND, i);
                GL30.glGetBooleani_v(GL11.GL_COLOR_WRITEMASK, i, mask);

                for (int channel = 0; channel < 4; channel++)
                {
                    this.masks[i][channel] = mask.get(channel) != 0;
                }

                if (this.separateBlend)
                {
                    this.factors[i][0] = GL30.glGetIntegeri(GL14.GL_BLEND_SRC_RGB, i);
                    this.factors[i][1] = GL30.glGetIntegeri(GL14.GL_BLEND_DST_RGB, i);
                    this.factors[i][2] = GL30.glGetIntegeri(GL14.GL_BLEND_SRC_ALPHA, i);
                    this.factors[i][3] = GL30.glGetIntegeri(GL14.GL_BLEND_DST_ALPHA, i);
                    this.factors[i][4] = GL30.glGetIntegeri(GL20.GL_BLEND_EQUATION_RGB, i);
                    this.factors[i][5] = GL30.glGetIntegeri(GL20.GL_BLEND_EQUATION_ALPHA, i);
                }
            }
        }

        @Override
        public void close()
        {
            GL14.glBlendColor(this.blendColor[0], this.blendColor[1], this.blendColor[2], this.blendColor[3]);

            for (int i = 0; i < this.enabled.length; i++)
            {
                boolean[] mask = this.masks[i];
                int bits = (mask[0] ? 1 : 0) | (mask[1] ? 2 : 0) | (mask[2] ? 4 : 0) | (mask[3] ? 8 : 0);

                if (i < 8)
                {
                    if (this.enabled[i])
                    {
                        GlState._enableBlend(i);
                    }
                    else
                    {
                        GlState._disableBlend(i);
                    }

                    GlState._colorMask(i, bits);
                }
                else
                {
                    if (this.enabled[i])
                    {
                        GL30.glEnablei(GL11.GL_BLEND, i);
                    }
                    else
                    {
                        GL30.glDisablei(GL11.GL_BLEND, i);
                    }

                    GL30.glColorMaski(i, mask[0], mask[1], mask[2], mask[3]);
                }

                if (this.separateBlend)
                {
                    int[] values = this.factors[i];

                    if (GL.getCapabilities().OpenGL40)
                    {
                        GL40.glBlendFuncSeparatei(i, values[0], values[1], values[2], values[3]);
                        GL40.glBlendEquationSeparatei(i, values[4], values[5]);
                    }
                    else
                    {
                        ARBDrawBuffersBlend.glBlendFuncSeparateiARB(i, values[0], values[1], values[2], values[3]);
                        ARBDrawBuffersBlend.glBlendEquationSeparateiARB(i, values[4], values[5]);
                    }
                }
            }
        }
    }

    /** Lightweight depth scope for on-screen previews, without texture or buffer queries. */
    public static final class Depth implements AutoCloseable
    {
        private final boolean openGl = GlState.isOpenGl();
        private final boolean enabled = this.openGl && GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        private final boolean writable = this.openGl && GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        private final int function = this.openGl ? GL11.glGetInteger(GL11.GL_DEPTH_FUNC) : GL11.GL_LEQUAL;
        private final Boolean savedDepthTest = GlState.getDepthTestOverride();
        private final CompareOp savedDepthFunc = GlState.getDepthFuncOverride();

        public void prepare()
        {
            GlState._enableDepthTest();
            GlState._depthMask(true);
            GlState._depthFunc(DepthConvention.CLOSER_OR_EQUAL);
        }

        @Override
        public void close()
        {
            if (!this.openGl)
            {
                GlState.setDepthTestOverride(this.savedDepthTest);
                GlState.setDepthFuncOverride(this.savedDepthFunc);

                return;
            }

            GlState._depthMask(this.writable);
            GlState._depthFunc(this.function);
            if (this.enabled)
            {
                GlState._enableDepthTest();
            }
            else
            {
                GlState._disableDepthTest();
            }
        }
    }
}
