package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.window.MeshMode;
import mchorse.bbs_mod.mixin.client.ShaderProgramWindowAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.FogShape;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Native graphics state, framebuffer and mesh operations. */
public final class RenderBackend
{
    public static BufferBuilder begin(MeshMode mode, VertexFormat format)
    {
        BufferBuilder builder = Tessellator.getInstance().getBuffer();

        builder.begin(VertexFormat.DrawMode.valueOf(mode.name()), format);

        return builder;
    }

    public static void pushModelView()
    {
        RenderSystem.getModelViewStack().push();
    }

    public static void popModelView()
    {
        RenderSystem.getModelViewStack().pop();
    }

    public static void modelView(Matrix4f matrix)
    {
        RenderSystem.getModelViewStack().peek().getPositionMatrix().set(matrix);
    }

    public static SimpleFramebuffer framebuffer(int width, int height)
    {
        return new SimpleFramebuffer(width, height, true, MinecraftClient.IS_SYSTEM_MAC);
    }

    public static void resize(Framebuffer target, int width, int height)
    {
        target.resize(width, height, MinecraftClient.IS_SYSTEM_MAC);
    }

    public static void clear(Framebuffer target, float red, float green, float blue, float alpha)
    {
        target.setClearColor(red, green, blue, alpha);
        target.clear(MinecraftClient.IS_SYSTEM_MAC);
    }

    public static void projection(Matrix4f matrix, boolean orthographic)
    {
        RenderSystem.setProjectionMatrix(matrix, orthographic ? VertexSorter.BY_Z : VertexSorter.BY_DISTANCE);
    }

    public static void applyModelView()
    {
        RenderSystem.applyModelViewMatrix();
    }

    public static void bindShader(ShaderProgram shader)
    {
        RenderSystem.setShader(() -> shader);
    }

    public static void colorShader()
    {
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
    }

    public static ShaderProgram entityShader()
    {
        return GameRenderer.getRenderTypeEntityTranslucentProgram();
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
        private final Matrix4f matrix = new Matrix4f(RenderSystem.getProjectionMatrix());
        private final VertexSorter sorting = RenderSystem.getVertexSorting();

        @Override
        public void close()
        {
            RenderSystem.setProjectionMatrix(this.matrix, this.sorting);
        }
    }

    public static final class FogState implements AutoCloseable
    {
        private final float start = RenderSystem.getShaderFogStart();
        private final float end = RenderSystem.getShaderFogEnd();
        private final float[] color = RenderSystem.getShaderFogColor().clone();
        private final FogShape shape = RenderSystem.getShaderFogShape();

        @Override
        public void close()
        {
            RenderSystem.setShaderFogStart(this.start);
            RenderSystem.setShaderFogEnd(this.end);
            RenderSystem.setShaderFogColor(this.color[0], this.color[1], this.color[2], this.color[3]);
            RenderSystem.setShaderFogShape(this.shape);
        }
    }

    public static int colorTexture(Framebuffer target)
    {
        return target.getColorAttachment();
    }

    public static final class ColorState implements AutoCloseable
    {
        private final float[] color = RenderSystem.getShaderColor().clone();

        @Override
        public void close()
        {
            RenderSystem.setShaderColor(this.color[0], this.color[1], this.color[2], this.color[3]);
        }
    }

    public static final class ProgramState implements AutoCloseable
    {
        private final ShaderProgram shader = ShaderProgramWindowAccessor.bbs$getActiveProgram();
        private final int id = ShaderProgramWindowAccessor.bbs$getActiveProgramRef();

        @Override
        public void close()
        {
            ShaderProgramWindowAccessor.bbs$setActiveProgram(this.shader);
            ShaderProgramWindowAccessor.bbs$setActiveProgramRef(this.id);
        }
    }

    public static void enableDepthTest()
    {
        RenderSystem.enableDepthTest();
    }

    public static void disableDepthTest()
    {
        RenderSystem.disableDepthTest();
    }

    public static void enableCull()
    {
        RenderSystem.enableCull();
    }

    public static void disableCull()
    {
        RenderSystem.disableCull();
    }

    public static void enableBlend()
    {
        RenderSystem.enableBlend();
    }

    public static void disableBlend()
    {
        RenderSystem.disableBlend();
    }

    public static void defaultBlendFunc()
    {
        RenderSystem.defaultBlendFunc();
    }

    public static void disableScissor()
    {
        RenderSystem.disableScissor();
    }

    public static void depthMask(boolean enabled)
    {
        RenderSystem.depthMask(enabled);
    }

    public static void depthFunc(int function)
    {
        RenderSystem.depthFunc(function);
    }

    public static void setShaderColor(float red, float green, float blue, float alpha)
    {
        RenderSystem.setShaderColor(red, green, blue, alpha);
    }

    public static void viewport(int x, int y, int width, int height)
    {
        RenderSystem.viewport(x, y, width, height);
    }

    public static void lighting()
    {
        MinecraftClient.getInstance().gameRenderer.getLightmapTextureManager().enable();
        MinecraftClient.getInstance().gameRenderer.getOverlayTexture().setupOverlayColor();
    }

    public static void drawColorBuffer(BufferBuilder builder, MeshMode mode)
    {
        BufferRenderer.drawWithGlobalProgram(builder.end());
    }

    public static void drawFluidBuffer(BufferBuilder builder, ShaderProgram shader, boolean picking)
    {
        BufferRenderer.drawWithGlobalProgram(builder.end());
    }

    public static void bindFramebuffer(Framebuffer target)
    {
        target.beginWrite(true);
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
    {
        /* Modern BufferBuilder commits a vertex when its attributes are complete. */
    }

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
        BufferRenderer.drawWithGlobalProgram(builder.end());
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
