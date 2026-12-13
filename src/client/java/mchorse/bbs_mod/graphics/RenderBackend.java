package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.window.MeshMode;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.GlTexture;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Native graphics state, framebuffer and mesh operations. */
public final class RenderBackend
{
    public static BufferBuilder begin(MeshMode mode, VertexFormat format)
    {
        return Tessellator.getInstance().begin(VertexFormat.DrawMode.valueOf(mode.name()), format);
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

    public static SimpleFramebuffer framebuffer(int width, int height)
    {
        return new SimpleFramebuffer("bbs_offscreen", width, height, true);
    }

    public static void resize(Framebuffer target, int width, int height)
    {
        target.resize(width, height);
    }

    public static void clear(Framebuffer target, float red, float green, float blue, float alpha)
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

    public static void bindShader(ShaderProgram shader)
    {}

    public static void colorShader()
    {}

    public static ShaderProgram entityShader()
    {
        return BBSShaders.getProgram(RenderPipelines.ENTITY_TRANSLUCENT);
    }

    public static Supplier<ShaderProgram> fluidShader(FormRenderingContext context, Consumer<ShaderProgram> target)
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

    public static int colorTexture(Framebuffer target)
    {
        if (target == null || target.getColorAttachment() == null)
        {
            return 0;
        }

        return ((GlTexture) target.getColorAttachment()).getGlId();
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
        private final int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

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
        GlStateManager._enableBlend();
    }

    public static void disableBlend()
    {
        GlStateManager._disableBlend();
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
        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            RenderPipeline pipeline = mode == MeshMode.LINES
                ? RenderPipelines.LINES : RenderPipelines.GUI;
            ImmediateDraw.draw(built, pipeline);
        }
    }

    public static void drawFluidBuffer(BufferBuilder builder, ShaderProgram shader, boolean picking)
    {
        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            ImmediateDraw.draw(built, picking ? BBSShaders.pickerBillboardPipeline : BBSShaders.modelPipeline, shader);
        }
    }

    public static void bindFramebuffer(Framebuffer target)
    {
        mchorse.bbs_mod.graphics.Framebuffer.bindMinecraft(target);
    }

    public static Framebuffer mainFramebuffer()
    {
        return MinecraftClient.getInstance().getFramebuffer();
    }

    public static void flushConsumers()
    {
        MinecraftClient.getInstance().getBufferBuilders().getEntityVertexConsumers().draw();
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
        return begin(mode, VertexFormats.POSITION_TEXTURE_COLOR);
    }

    public static BufferBuilder beginPositionColor(MeshMode mode)
    {
        return begin(mode, VertexFormats.POSITION_COLOR);
    }

    public static void drawBuffer(BufferBuilder builder)
    {
        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            ImmediateDraw.draw(built, RenderPipelines.GUI_TEXTURED);
        }
    }

    public static void vertexPosTexColor(BufferBuilder builder, float x, float y, float z, float u, float v, int r, int g, int b, int a)
    {
        builder.vertex(x, y, z).texture(u, v).color(r, g, b, a);
    }

    public static void vertexPosColor(BufferBuilder builder, float x, float y, float z, float r, float g, float b, float a)
    {
        builder.vertex(x, y, z).color(r, g, b, a);
    }

    private RenderBackend()
    {}
}
