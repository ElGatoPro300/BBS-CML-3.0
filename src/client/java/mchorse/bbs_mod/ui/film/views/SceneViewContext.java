package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.graphics.window.SceneContext;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.profiler.Profiler;

import org.joml.Matrix4f;

/**
 * Fabric reuses its context for the primary pass; retain the secondary perspective explicitly.
 */
public record SceneViewContext(
    WorldRenderer worldRenderer,
    MatrixStack matrixStack,
    float tickDelta,
    long limitTime,
    boolean blockOutlines,
    Camera camera,
    GameRenderer gameRenderer,
    LightmapTextureManager lightmapTextureManager,
    Matrix4f projectionMatrix,
    Matrix4f positionMatrix,
    ClientWorld world,
    Profiler profiler,
    boolean advancedTranslucency,
    VertexConsumerProvider consumers,
    Frustum frustum) implements WorldRenderContext, SceneContext
{
    static SceneViewContext capture(SceneContext frame, Position pose)
    {
        WorldRenderContext context = (WorldRenderContext) frame.nativeContext();
        SceneViewCamera camera = new SceneViewCamera();

        camera.configure(pose);

        return new SceneViewContext(context.worldRenderer(), new MatrixStack(), context.tickDelta(), context.limitTime(), false,
            camera, context.gameRenderer(), context.lightmapTextureManager(), new Matrix4f(context.projectionMatrix()),
            new Matrix4f(context.matrixStack().peek().getPositionMatrix()), context.world(), context.profiler(), context.advancedTranslucency(),
            context.consumers(), context.frustum());
    }

    public static SceneViewContext wrap(WorldRenderContext context)
    {
        return new SceneViewContext(context.worldRenderer(), context.matrixStack(), context.tickDelta(), context.limitTime(), context.blockOutlines(),
            context.camera(), context.gameRenderer(), context.lightmapTextureManager(), new Matrix4f(context.projectionMatrix()),
            new Matrix4f(context.matrixStack().peek().getPositionMatrix()), context.world(), context.profiler(), context.advancedTranslucency(),
            context.consumers(), context.frustum());
    }

    @Override
    public Object nativeContext()
    {
        return this;
    }

    @Override
    public float delta()
    {
        return this.tickDelta;
    }
}
