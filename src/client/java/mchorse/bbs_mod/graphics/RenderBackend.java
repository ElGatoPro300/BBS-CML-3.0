package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.graphics.window.MeshMode;

import net.minecraft.client.Minecraft;

import org.joml.Matrix4f;
import org.joml.Vector4f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.GlTexture;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Native graphics state, framebuffer and mesh operations. */
public final class RenderBackend
{
    public static BufferBuilder begin(MeshMode mode, VertexFormat format)
    {
        return Tesselator.getInstance().begin(PrimitiveTopology.valueOf(mode.name()), format);
    }

    public static void pushModelView()
    {
        RenderSystem.getModelViewStack().pushMatrix();
    }

    public static void popModelView()
    {
        RenderSystem.getModelViewStack().popMatrix();
    }

    public static void modelView(Matrix4f matrix)
    {
        RenderSystem.getModelViewStack().set(matrix);
    }

    public static TextureTarget framebuffer(int width, int height)
    {
        return new TextureTarget("bbs_offscreen", width, height, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
    }

    public static void resize(RenderTarget target, int width, int height)
    {
        target.resize(width, height);
    }

    public static void clear(RenderTarget target, float red, float green, float blue, float alpha)
    {
        Framebuffer.bindMinecraft(target);

        if (!GlState.isOpenGl())
        {
            if (target == null)
            {
                return;
            }

            GpuDevice device = RenderSystem.tryGetDevice();
            GpuTexture color = target.getColorTexture();
            GpuTexture depth = target.getDepthTexture();

            if (device != null && color != null && !color.isClosed())
            {
                CommandEncoder encoder = device.createCommandEncoder();

                if (depth != null && !depth.isClosed())
                {
                    encoder.clearColorAndDepthTextures(color, new Vector4f(red, green, blue, alpha), depth, DepthConvention.FARTHEST);
                }
                else
                {
                    encoder.clearColorTexture(color, new Vector4f(red, green, blue, alpha));
                }
            }

            return;
        }

        GL11.glClearColor(red, green, blue, alpha);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
    }

    public static void projection(Matrix4f matrix, boolean orthographic)
    {
        BBSRendering.setProjectionMatrix(matrix, orthographic ? ProjectionType.ORTHOGRAPHIC : ProjectionType.PERSPECTIVE);
    }

    public static void applyModelView()
    {}

    public static void bindShader(GlProgram shader)
    {}

    public static void colorShader()
    {}

    public static GlProgram entityShader()
    {
        return BBSShaders.getProgram(BbsRenderPipelines.ENTITY_TRANSLUCENT);
    }

    public static Supplier<GlProgram> fluidShader(FormRenderingContext context, Consumer<GlProgram> target)
    {
        if (context.isPicking())
        {
            target.accept(BBSShaders.getPickerBillboardProgram());

            return BBSShaders::getPickerBillboardProgram;
        }

        return RenderBackend::entityShader;
    }

    public static final class ProjectionState implements AutoCloseable
    {
        private final Matrix4f matrix = new Matrix4f(ShaderDrawScope.readProjection());
        private final ProjectionType sorting = RenderSystem.getProjectionType();

        @Override
        public void close()
        {
            BBSRendering.setProjectionMatrix(this.matrix, this.sorting);
        }
    }

    public static final class FogState implements AutoCloseable
    {
        @Override
        public void close()
        {}
    }

    public static int colorTexture(RenderTarget target)
    {
        if (target == null || target.getColorTexture() == null)
        {
            return 0;
        }

        if (!GlState.isOpenGl())
        {
            return GpuTextureRegistry.idForView(
                target.getColorTextureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST)
            );
        }

        return target.getColorTexture() instanceof GlTexture gl ? gl.glId() : 0;
    }

    public static final class ColorState implements AutoCloseable
    {
        private final float[] color = ShaderDrawScope.getColorArray();

        @Override
        public void close()
        {
            ShaderDrawScope.setColor(this.color[0], this.color[1], this.color[2], this.color[3]);
        }
    }

    public static final class ProgramState implements AutoCloseable
    {
        private final boolean openGl = GlState.isOpenGl();
        private final int program = this.openGl ? GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) : 0;

        @Override
        public void close()
        {
            if (this.openGl)
            {
                GlState._glUseProgram(this.program);
            }
        }
    }

    public static void enableDepthTest()
    {
        GlState._enableDepthTest();
    }

    public static void disableDepthTest()
    {
        GlState._disableDepthTest();
    }

    public static void enableCull()
    {
        GlState._enableCull();
    }

    public static void disableCull()
    {
        GlState._disableCull();
    }

    public static void enableBlend()
    {
        GlState._enableBlend(0);
    }

    public static void disableBlend()
    {
        GlState._disableBlend(0);
    }

    public static void defaultBlendFunc()
    {
        GlState._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
    }

    public static void disableScissor()
    {
        GlState._disableScissorTest();
    }

    public static void depthMask(boolean enabled)
    {
        GlState._depthMask(enabled);
    }

    public static void depthFunc(int function)
    {
        GlState._depthFunc(function);
    }

    public static void setShaderColor(float red, float green, float blue, float alpha)
    {
        ShaderDrawScope.setColor(red, green, blue, alpha);
    }

    public static void viewport(int x, int y, int width, int height)
    {
        GlState._viewport(x, y, width, height);
    }

    public static void lighting()
    {
        FormLighting.get().entity();
    }

    public static void drawColorBuffer(BufferBuilder builder, MeshMode mode)
    {
        MeshData built = builder.build();

        if (built != null)
        {
            RenderPipeline pipeline = mode == MeshMode.LINES
                ? BbsRenderPipelines.LINES : BbsRenderPipelines.GUI_COLOR;
            ImmediateDraw.draw(built, pipeline);
        }
    }

    public static void drawFluidBuffer(BufferBuilder builder, GlProgram shader, boolean picking)
    {
        MeshData built = builder.build();

        if (built != null)
        {
            ImmediateDraw.draw(built, picking ? BBSShaders.pickerBillboardPipeline : BBSShaders.modelPipeline, shader);
        }
    }

    public static void bindFramebuffer(RenderTarget target)
    {
        Framebuffer.bindMinecraft(target);
    }

    public static RenderTarget mainFramebuffer()
    {
        return Minecraft.getInstance().gameRenderer.mainRenderTarget();
    }

    public static void flushConsumers()
    {
        /* No-op in 26.2: SubmitNodeStorage flushes at pass end. */
    }

    public static Matrix4f perspective(float fov, float aspect, float near, float far)
    {
        return new Matrix4f().perspective(fov, aspect, near, far);
    }

    public static Matrix4f orthographic(float width, float height)
    {
        return new Matrix4f().setOrtho(0F, width, height, 0F, 1000F, 3000F);
    }

    public static void finishVertex(BufferBuilder builder)
    {}

    public static BufferBuilder beginPositionTexColor(MeshMode mode)
    {
        return begin(mode, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    public static BufferBuilder beginPositionColor(MeshMode mode)
    {
        return begin(mode, DefaultVertexFormat.POSITION_COLOR);
    }

    public static void drawBuffer(BufferBuilder builder)
    {
        MeshData built = builder.build();

        if (built != null)
        {
            ImmediateDraw.draw(built, BbsRenderPipelines.GUI_TEXTURED.pipeline());
        }
    }

    public static void vertexPosTexColor(BufferBuilder builder, float x, float y, float z, float u, float v, int r, int g, int b, int a)
    {
        builder.addVertex(x, y, z).setUv(u, v).setColor(r, g, b, a);
    }

    public static void vertexPosColor(BufferBuilder builder, float x, float y, float z, float r, float g, float b, float a)
    {
        builder.addVertex(x, y, z).setColor(r, g, b, a);
    }

    private RenderBackend()
    {}
}
