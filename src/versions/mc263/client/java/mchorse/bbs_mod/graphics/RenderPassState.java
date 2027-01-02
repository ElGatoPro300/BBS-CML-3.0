package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.mixin.client.GlCommandEncoderAccessor;
import mchorse.bbs_mod.mixin.client.GpuDeviceAccessor;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.GpuDeviceBackend;
import com.mojang.blaze3d.systems.RenderSystem;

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

/** Restores Minecraft's cached state and GL bindings after a scoped offscreen pass. */
public final class RenderPassState implements AutoCloseable
{
    private final GpuBufferSlice projection = RenderSystem.getProjectionMatrixBuffer();
    private final ProjectionType projectionType = RenderSystem.getProjectionType();
    private final GpuBufferSlice lights = RenderSystem.getShaderLights();
    private final GpuBufferSlice fog = RenderSystem.getShaderFog();
    public final int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
    public final int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
    public final int[] viewport = new int[4];
    private final int[] scissorBox = new int[4];
    private final int activeTexture = Math.max(GL13.GL_TEXTURE0, GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE));
    private final int[] textures;
    private final int[] samplers;

    private final Depth depth = new Depth();
    private final boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
    private final boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
    private final boolean layerScissor = RenderSystem.getScissorStateForRenderTypeDraws().enabled();
    private final int[] layerScissorBox = {
        RenderSystem.getScissorStateForRenderTypeDraws().x(),
        RenderSystem.getScissorStateForRenderTypeDraws().y(),
        RenderSystem.getScissorStateForRenderTypeDraws().width(),
        RenderSystem.getScissorStateForRenderTypeDraws().height()
    };
    private final boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
    private final boolean stencil = GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
    private final boolean polygonOffset = GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_FILL);
    private final boolean srgb = GL11.glIsEnabled(GL30.GL_FRAMEBUFFER_SRGB);
    private final boolean dither = GL11.glIsEnabled(GL11.GL_DITHER);
    private final int srcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
    private final int dstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
    private final int srcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
    private final int dstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
    private final int equationRgb = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_RGB);
    private final int equationAlpha = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_ALPHA);
    private final int vao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
    private final int arrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
    private final int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
    private final boolean[] colorMask = new boolean[4];
    private final ColorBuffers colorBuffers;

    /**
     * The command encoder caches the last program and pipeline independently of GlStateManager,
     * and skips re-applying depth, blend and bias state when the next draw uses the same pipeline.
     */
    public static void invalidateEncoderState()
    {
        GpuDeviceBackend backend = ((GpuDeviceAccessor) RenderSystem.getDevice()).bbs$getBackend();
        GlCommandEncoderAccessor encoder = (GlCommandEncoderAccessor) backend.createCommandEncoder();

        encoder.bbs$setCurrentProgram(null);
        encoder.bbs$setCurrentPipeline(null);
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
        int units = shaderPack ? GL11.glGetInteger(GL20.GL_MAX_TEXTURE_IMAGE_UNITS) : ProgramBindings.SAMPLERS;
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
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + i);
            this.textures[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            this.samplers[i] = GL30.glGetIntegeri(GL33.GL_SAMPLER_BINDING, i);
        }

        GlStateManager._activeTexture(this.activeTexture);
    }

    public void prepareMask(int width, int height)
    {
        GlStateManager._viewport(0, 0, width, height);
        GlStateManager._enableDepthTest();
        DepthConvention.depthCloserOrEqual();
        GlStateManager._depthMask(true);
        GlStateManager._disableBlend();
        BBSRendering.colorMask(true, true, true, true);
        GL11.glDisable(GL11.GL_STENCIL_TEST);
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);

        if (this.scissor)
        {
            GlStateManager._enableScissorTest();
            GlStateManager._scissorBox(this.scissorBox[0] - this.viewport[0], this.scissorBox[1] - this.viewport[1], this.scissorBox[2], this.scissorBox[3]);
        }
    }

    @Override
    public void close()
    {
        if (this.layerScissor)
        {
            RenderSystem.enableScissorForRenderTypeDraws(this.layerScissorBox[0], this.layerScissorBox[1], this.layerScissorBox[2], this.layerScissorBox[3]);
        }
        else
        {
            RenderSystem.disableScissorForRenderTypeDraws();
        }
        this.restore();
    }

    /** Goes back to the framebuffer that was drawn to, and leaves the rest. */
    public void restoreTarget()
    {
        GlState.rebindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, this.draw);
    }

    public void restore()
    {
        RenderSystem.setProjectionMatrix(this.projection, this.projectionType);
        RenderSystem.setShaderLights(this.lights);
        RenderSystem.setShaderFog(this.fog);
        GlState.rebindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, this.draw);
        GlState.rebindFramebuffer(GL30.GL_READ_FRAMEBUFFER, this.read);
        invalidateEncoderState();
        this.restoreViewport();
        this.depth.close();
        setCapability(GL11.GL_BLEND, this.blend);
        setCapability(GL11.GL_CULL_FACE, this.cull);
        if (this.blend)
        {
            GlStateManager._enableBlend();
        }
        else
        {
            GlStateManager._disableBlend();
        }
        if (this.cull)
        {
            GlStateManager._enableCull();
        }
        else
        {
            GlStateManager._disableCull();
        }
        setCapability(GL11.GL_STENCIL_TEST, this.stencil);
        setCapability(GL11.GL_POLYGON_OFFSET_FILL, this.polygonOffset);
        /* The draws of this pass can leave the game remembering the other one */
        if (this.polygonOffset)
        {
            GlState.enablePolygonOffset();
        }
        else
        {
            GlState.disablePolygonOffset();
        }
        setCapability(GL30.GL_FRAMEBUFFER_SRGB, this.srgb);
        setCapability(GL11.GL_DITHER, this.dither);
        BBSRendering.colorMask(this.colorMask[0], this.colorMask[1], this.colorMask[2], this.colorMask[3]);
        GlStateManager._blendFuncSeparate(this.srcRgb, this.dstRgb, this.srcAlpha, this.dstAlpha);
        GL20.glBlendEquationSeparate(this.equationRgb, this.equationAlpha);
        if (this.colorBuffers != null)
        {
            this.colorBuffers.close();
        }

        for (int i = 0; i < this.textures.length; i++)
        {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + i);
            int texture = this.textures[i];
            int sampler = this.samplers[i];

            GlState.rebindTexture(texture == 0 || GL11.glIsTexture(texture) ? texture : 0);
            BBSRendering.bindSampler(i, sampler == 0 || GL33.glIsSampler(sampler) ? sampler : 0);
        }

        GlStateManager._activeTexture(this.activeTexture);
        GlStateManager._glUseProgram(this.program);
        GL30.glBindVertexArray(this.vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.arrayBuffer);
        /* Element-buffer bindings belong to their VAO and the engine index-buffer cache. */
    }

    public void restoreViewport()
    {
        GlStateManager._viewport(this.viewport[0], this.viewport[1], this.viewport[2], this.viewport[3]);

        /* Both the real one and the one that the game remembers, or it can skip the next change */
        setCapability(GL11.GL_SCISSOR_TEST, this.scissor);

        if (this.scissor)
        {
            GlStateManager._enableScissorTest();
            GlStateManager._scissorBox(this.scissorBox[0], this.scissorBox[1], this.scissorBox[2], this.scissorBox[3]);
        }
        else
        {
            GlStateManager._disableScissorTest();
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
                        GlStateManager._enableBlend(i);
                    }
                    else
                    {
                        GlStateManager._disableBlend(i);
                    }

                    GlStateManager._colorMask(i, bits);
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
        private final boolean enabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        private final boolean writable = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        private final int function = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);

        public void prepare()
        {
            GlStateManager._enableDepthTest();
            GlStateManager._depthMask(true);
            DepthConvention.depthCloserOrEqual();
        }

        @Override
        public void close()
        {
            GlStateManager._depthMask(this.writable);
            GlStateManager._depthFunc(this.function);
            if (this.enabled)
            {
                GlStateManager._enableDepthTest();
            }
            else
            {
                GlStateManager._disableDepthTest();
            }
        }
    }

}
