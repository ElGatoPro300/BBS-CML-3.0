package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.window.MeshMode;
import mchorse.bbs_mod.mixin.client.ShaderProgramWindowAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;

import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Native graphics state, framebuffer and mesh operations. */
public final class RenderBackend
{
    public static BufferBuilder begin(MeshMode mode, VertexFormat format)
    {
        BufferBuilder builder = Tesselator.getInstance().getBuilder();

        builder.begin(VertexFormat.Mode.valueOf(mode.name()), format);

        return builder;
    }

    public static void pushModelView()
    {
        RenderSystem.getModelViewStack().pushPose();
    }

    public static void popModelView()
    {
        RenderSystem.getModelViewStack().popPose();
    }

    public static void modelView(Matrix4f matrix)
    {
        RenderSystem.getModelViewStack().last().pose().set(matrix);
    }

    public static TextureTarget framebuffer(int width, int height)
    {
        return new TextureTarget(width, height, true, Minecraft.ON_OSX);
    }

    public static void resize(RenderTarget target, int width, int height)
    {
        target.resize(width, height, Minecraft.ON_OSX);
    }

    public static void clear(RenderTarget target, float red, float green, float blue, float alpha)
    {
        target.setClearColor(red, green, blue, alpha);
        target.clear(Minecraft.ON_OSX);
    }

    public static void projection(Matrix4f matrix, boolean orthographic)
    {
        RenderSystem.setProjectionMatrix(matrix, orthographic ? VertexSorting.ORTHOGRAPHIC_Z : VertexSorting.DISTANCE_TO_ORIGIN);
    }

    public static void applyModelView()
    {
        RenderSystem.applyModelViewMatrix();
    }

    public static void bindShader(ShaderInstance shader)
    {
        RenderSystem.setShader(() -> shader);
    }

    public static void colorShader()
    {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
    }

    public static ShaderInstance entityShader()
    {
        return GameRenderer.getRendertypeEntityTranslucentShader();
    }

    public static Supplier<ShaderInstance> fluidShader(FormRenderingContext context, Consumer<ShaderInstance> target)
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
        private final VertexSorting sorting = RenderSystem.getVertexSorting();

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

    public static int colorTexture(RenderTarget target)
    {
        return target.getColorTextureId();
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
        private final ShaderInstance shader = ShaderProgramWindowAccessor.bbs$getActiveProgram();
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
        Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
        Minecraft.getInstance().gameRenderer.overlayTexture().setupOverlayColor();
    }

    public static void drawColorBuffer(BufferBuilder builder, MeshMode mode)
    {
        BufferUploader.drawWithShader(builder.end());
    }

    public static void drawFluidBuffer(BufferBuilder builder, ShaderInstance shader, boolean picking)
    {
        BufferUploader.drawWithShader(builder.end());
    }

    public static void bindFramebuffer(RenderTarget target)
    {
        target.bindWrite(true);
    }

    public static RenderTarget mainFramebuffer()
    {
        return Minecraft.getInstance().getMainRenderTarget();
    }

    public static void flushConsumers()
    {
        Minecraft.getInstance().renderBuffers().bufferSource().endBatch();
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
        return begin(mode, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    public static BufferBuilder beginPositionColor(MeshMode mode)
    {
        return begin(mode, DefaultVertexFormat.POSITION_COLOR);
    }

    public static void drawBuffer(BufferBuilder builder)
    {
        BufferUploader.drawWithShader(builder.end());
    }

    public static void vertexPosTexColor(BufferBuilder builder, float x, float y, float z, float u, float v, int r, int g, int b, int a)
    {
        builder.vertex(x, y, z).uv(u, v).color(r, g, b, a);
    }

    public static void vertexPosColor(BufferBuilder builder, float x, float y, float z, float r, float g, float b, float a)
    {
        builder.vertex(x, y, z).color(r, g, b, a);
    }

    private RenderBackend()
    {}
}
