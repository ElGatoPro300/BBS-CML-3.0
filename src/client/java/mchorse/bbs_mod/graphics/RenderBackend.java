package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.window.MeshMode;

import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.renderer.RenderPipelines;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import mchorse.bbs_mod.client.render.Tesselator;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;

import org.joml.Matrix4f;

import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.vertex.VertexFormat;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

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
        mchorse.bbs_mod.graphics.Framebuffer.bindMinecraft(target);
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
        return BBSShaders.getProgram(RenderPipelines.ENTITY_TRANSLUCENT);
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

        return ((com.mojang.renderpearl.backend.opengl.GlTexture) target.getColorTexture()).glId();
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
        private final int program = GL11.glGetInteger(org.lwjgl.opengl.GL20.GL_CURRENT_PROGRAM);

        @Override
        public void close()
        {
            GlStateManager._glUseProgram(this.program);
        }
    }

    public static void enableDepthTest()
    {
        GlStateManager._enableDepthTest();
    }

    public static void disableDepthTest()
    {
        GlStateManager._disableDepthTest();
    }

    public static void enableCull()
    {
        GlStateManager._enableCull();
    }

    public static void disableCull()
    {
        GlStateManager._disableCull();
    }

    public static void enableBlend()
    {
        GlStateManager._enableBlend(0);
    }

    public static void disableBlend()
    {
        GlStateManager._disableBlend(0);
    }

    public static void defaultBlendFunc()
    {
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
    }

    public static void disableScissor()
    {
        GlStateManager._disableScissorTest();
    }

    public static void depthMask(boolean enabled)
    {
        GlStateManager._depthMask(enabled);
    }

    public static void depthFunc(int function)
    {
        GlStateManager._depthFunc(function);
    }

    public static void setShaderColor(float red, float green, float blue, float alpha)
    {
        ShaderDrawScope.setColor(red, green, blue, alpha);
    }

    public static void viewport(int x, int y, int width, int height)
    {
        GlStateManager._viewport(x, y, width, height);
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
                ? RenderPipelines.LINES : RenderPipelines.GUI;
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
        mchorse.bbs_mod.graphics.Framebuffer.bindMinecraft(target);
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
            ImmediateDraw.draw(built, RenderPipelines.GUI_TEXTURED);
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
