package mchorse.bbs_mod.graphics.window;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.film.FilmControllerContext;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.mixin.client.ShaderProgramWindowAccessor;
import mchorse.bbs_mod.ui.film.controller.FilmEditorController;
import mchorse.bbs_mod.ui.film.views.SceneViewContext;
import mchorse.bbs_mod.ui.film.views.ViewPickingController;
import mchorse.bbs_mod.ui.framework.UIContext;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.FogShape;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;

import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Engine adapter methods; feature orchestration remains shared.
 */
public final class EngineApi
{
    private EngineApi()
    {}

    public static BufferBuilder begin(MeshMode mode, VertexFormat format)
    {
        return Tessellator.getInstance().begin(VertexFormat.DrawMode.valueOf(mode.name()), format);
    }

    public static float delta()
    {
        return MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(false);
    }

    public static float delta(SceneContext context)
    {
        return context.delta();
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

    public static void frustum(Camera camera, Matrix4f view, Matrix4f projection)
    {
        MinecraftClient.getInstance().worldRenderer.setupFrustum(camera.getPos(), view, projection);
    }

    public static void fog(Camera camera, float delta)
    {
        MinecraftClient client = MinecraftClient.getInstance();

        BackgroundRenderer.render(camera, delta, client.world, client.options.getViewDistance().getValue(), 0F);
        BackgroundRenderer.applyFogColor();
    }

    public static void renderWorld(Camera camera, Matrix4f view, Matrix4f projection)
    {
        MinecraftClient client = MinecraftClient.getInstance();

        client.worldRenderer.render(client.getRenderTickCounter(), false, camera, client.gameRenderer,
            client.gameRenderer.getLightmapTextureManager(), view, projection);
    }

    public static final class CameraState implements AutoCloseable
    {
        private final Matrix4f camera = new Matrix4f(BBSRendering.camera);
        private final Matrix3f inverse = new Matrix3f(InverseView.get());

        @Override
        public void close()
        {
            BBSRendering.camera.set(this.camera);
            InverseView.set(this.inverse);
        }
    }

    public static void worldChanges(Runnable changed, Runnable unloaded)
    {
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, world) ->
        {
            changed.run();

            if (world == null)
            {
                unloaded.run();
            }
        });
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

        return EngineApi::entityShader;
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

    public static SceneContext wrap(Object context)
    {
        return SceneViewContext.wrap((WorldRenderContext) context);
    }

    public static FilmControllerContext setupFilm(
        FilmControllerContext target,
        FilmEditorController controller,
        IEntity entity,
        Replay replay,
        SceneContext context)
    {
        return target.setup(controller.getEntities(), entity, replay, (WorldRenderContext) context.nativeContext());
    }

    public static void pickingContext(ViewPickingController picker, SceneContext context)
    {
        picker.setWorldRenderContext((WorldRenderContext) context.nativeContext());
    }

    public static void renderPicking(ViewPickingController picker, SceneContext context, UIContext ui, boolean objects)
    {
        picker.renderObjects((WorldRenderContext) context.nativeContext(), ui, objects);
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

    public static Vec3d cameraPosition(Camera camera)
    {
        return camera.getPos();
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

    public static final class WorldPass implements AutoCloseable
    {
        private final NativeWorldPass backend = new NativeWorldPass();

        public void render(Camera camera, Matrix4f view, Matrix4f projection)
        {
            this.backend.render(camera, view, projection);
        }

        @Override
        public void close()
        {
            this.backend.close();
        }
    }

    public static Vec3d previousPosition(Entity entity)
    {
        return new Vec3d(entity.prevX, entity.prevY, entity.prevZ);
    }

    public static Framebuffer mainFramebuffer()
    {
        return MinecraftClient.getInstance().getFramebuffer();
    }

    public static Screen currentScreen()
    {
        return MinecraftClient.getInstance().currentScreen;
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

    public static final class TerrainPrograms implements AutoCloseable
    {
        public Object nativePrograms()
        {
            /* Modern Iris owns terrain programs inside each world pipeline. */
            return null;
        }

        @Override
        public void close()
        {}
    }

    public static Matrix4f cameraView(Camera camera, float roll)
    {
        return new Matrix4f().rotateZ((float) Math.toRadians(roll))
            .rotate(camera.getRotation().conjugate(new Quaternionf()));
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
}
