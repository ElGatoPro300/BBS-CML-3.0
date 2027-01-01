package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.graphics.window.SceneContext;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.util.profiling.ProfilerFiller;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;

/**
 * Fabric reuses its context for the primary pass; retain the secondary perspective explicitly.
 */
public record SceneViewContext(
    LevelRenderer worldRenderer,
    PoseStack matrixStack,
    DeltaTracker tickCounter,
    boolean blockOutlines,
    Camera camera,
    GameRenderer gameRenderer,
    LightTexture lightmapTextureManager,
    Matrix4f projectionMatrix,
    Matrix4f positionMatrix,
    ClientLevel world,
    ProfilerFiller profiler,
    boolean advancedTranslucency,
    MultiBufferSource consumers,
    Frustum frustum) implements WorldRenderContext, SceneContext
{
    static SceneViewContext capture(SceneContext frame, Position pose)
    {
        WorldRenderContext context = (WorldRenderContext) frame.nativeContext();
        SceneViewCamera camera = new SceneViewCamera();

        camera.configure(pose);

        return new SceneViewContext(context.worldRenderer(), new PoseStack(), context.tickCounter(), false,
            camera, context.gameRenderer(), context.lightmapTextureManager(), new Matrix4f(context.projectionMatrix()),
            new Matrix4f(context.positionMatrix()), context.world(), context.profiler(), context.advancedTranslucency(),
            context.consumers(), context.frustum());
    }

    public static SceneViewContext wrap(WorldRenderContext context)
    {
        return new SceneViewContext(context.worldRenderer(), context.matrixStack(), context.tickCounter(), context.blockOutlines(),
            context.camera(), context.gameRenderer(), context.lightmapTextureManager(), new Matrix4f(context.projectionMatrix()),
            new Matrix4f(context.positionMatrix()), context.world(), context.profiler(), context.advancedTranslucency(),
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
        return this.tickCounter.getGameTimeDeltaPartialTick(false);
    }

    @Override
    public float deltaUnfrozen()
    {
        return this.tickCounter.getGameTimeDeltaPartialTick(true);
    }
}
