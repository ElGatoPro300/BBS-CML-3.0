package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.window.SceneContext;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.SectionRenderState;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.state.WorldRenderState;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

/**
 * Fabric reuses its context for the primary pass; retain the secondary perspective explicitly.
 */
public record SceneViewContext(
    WorldRenderContext delegate,
    MatrixStack matrices,
    Camera camera,
    Matrix4f projectionMatrix,
    Matrix4f positionMatrix) implements WorldRenderContext, SceneContext
{
    static SceneViewContext capture(SceneContext frame, Position pose)
    {
        WorldRenderContext context = (WorldRenderContext) frame.nativeContext();
        SceneViewCamera camera = new SceneViewCamera();

        camera.configure(pose);
        camera.getRotation().set(frame.camera().getRotation());

        return new SceneViewContext(context, new MatrixStack(), camera,
            new Matrix4f(frame.projectionMatrix()), new Matrix4f(frame.positionMatrix()));
    }

    public static SceneViewContext wrap(WorldRenderContext context)
    {
        /* The world renderer puts the camera view on RenderSystem, outside Fabric's entity matrices. */
        return new SceneViewContext(context, context.matrices(), MinecraftClient.getInstance().gameRenderer.getCamera(),
            new Matrix4f(ShaderDrawScope.readProjection()), new Matrix4f(BBSRendering.getModelViewMatrix()));
    }

    @Override
    public WorldRenderer worldRenderer()
    {
        return this.delegate.worldRenderer();
    }

    @Override
    public WorldRenderState worldState()
    {
        return this.delegate.worldState();
    }

    @Override
    public SectionRenderState sectionState()
    {
        return this.delegate.sectionState();
    }

    @Override
    public OrderedRenderCommandQueue commandQueue()
    {
        return this.delegate.commandQueue();
    }

    @Override
    public VertexConsumerProvider consumers()
    {
        return this.delegate.consumers();
    }

    @Override
    public MatrixStack matrices()
    {
        return this.matrices;
    }

    @Override
    public GameRenderer gameRenderer()
    {
        return this.delegate.gameRenderer();
    }

    public MatrixStack matrixStack()
    {
        return this.matrices;
    }

    @Override
    public Object nativeContext()
    {
        return this;
    }

    @Override
    public float delta()
    {
        return MinecraftClient.getInstance().getRenderTickCounter().getTickProgress(false);
    }
}
