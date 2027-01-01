package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.window.MeshMode;
import mchorse.bbs_mod.platform.BoundProgram;
import mchorse.bbs_mod.platform.Meshes;
import mchorse.bbs_mod.platform.ModelViews;
import mchorse.bbs_mod.platform.Programs;
import mchorse.bbs_mod.platform.ProjectionKind;
import mchorse.bbs_mod.platform.RenderTargets;
import mchorse.bbs_mod.platform.ShaderFog;
import mchorse.bbs_mod.platform.Vertices;

import net.minecraft.client.Minecraft;

import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Native graphics state, framebuffer and mesh operations. */
public final class RenderBackend
{
    public static BufferBuilder begin(MeshMode mode, VertexFormat format)
    {
        return Meshes.begin(VertexFormat.Mode.valueOf(mode.name()), format);
    }

    public static void pushModelView()
    {
        ModelViews.push();
    }

    public static void popModelView()
    {
        ModelViews.pop();
    }

    public static void modelView(Matrix4f matrix)
    {
        ModelViews.set(matrix);
    }

    public static TextureTarget framebuffer(int width, int height)
    {
        return RenderTargets.create(width, height);
    }

    public static void resize(RenderTarget target, int width, int height)
    {
        RenderTargets.resize(target, width, height);
    }

    public static void clear(RenderTarget target, float red, float green, float blue, float alpha)
    {
        target.setClearColor(red, green, blue, alpha);
        RenderTargets.clear(target);
    }

    public static void projection(Matrix4f matrix, boolean orthographic)
    {
        (orthographic ? ProjectionKind.ORTHOGRAPHIC : ProjectionKind.PERSPECTIVE).set(matrix);
    }

    public static void applyModelView()
    {
        ModelViews.apply();
    }

    public static void bindShader(GpuProgram shader)
    {
        Programs.use(shader);
    }

    public static void colorShader()
    {
        Programs.use(Programs::positionColor);
    }

    public static GpuProgram entityShader()
    {
        return Programs.entityTranslucent();
    }

    public static Supplier<GpuProgram> fluidShader(FormRenderingContext context, Consumer<GpuProgram> target)
    {
        if (context.isPicking())
        {
            target.accept(BBSPrograms.getPickerBillboardProgram());

            return BBSPrograms::getPickerBillboardProgram;
        }

        return RenderBackend::entityShader;
    }

    public static final class ProjectionState implements AutoCloseable
    {
        private final Matrix4f matrix = new Matrix4f(RenderSystem.getProjectionMatrix());
        private final ProjectionKind kind = ProjectionKind.exact();

        @Override
        public void close()
        {
            this.kind.set(this.matrix);
        }
    }

    public static final class FogState implements AutoCloseable
    {
        private final ShaderFog fog = ShaderFog.capture();

        @Override
        public void close()
        {
            this.fog.apply();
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
        private final BoundProgram program = new BoundProgram();

        @Override
        public void close()
        {
            this.program.close();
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
        Meshes.draw(builder);
    }

    public static void drawFluidBuffer(BufferBuilder builder, GpuProgram shader, boolean picking)
    {
        Meshes.draw(builder);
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
        Meshes.draw(builder);
    }

    public static void vertexPosTexColor(BufferBuilder builder, float x, float y, float z, float u, float v, int r, int g, int b, int a)
    {
        Vertices.positionTextureColor(builder, x, y, z, u, v, r, g, b, a);
    }

    public static void vertexPosColor(BufferBuilder builder, float x, float y, float z, float r, float g, float b, float a)
    {
        Vertices.positionColor(builder, x, y, z, r, g, b, a);
    }

    private RenderBackend()
    {}
}
