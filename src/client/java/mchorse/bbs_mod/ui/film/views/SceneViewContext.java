package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.window.SceneContext;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.state.level.LevelRenderState;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;

/**
 * Fabric reuses its context for the primary pass; retain the secondary perspective explicitly.
 */
public record SceneViewContext(
    LevelRenderContext delegate,
    PoseStack poseStack,
    Camera camera,
    Matrix4f projectionMatrix,
    Matrix4f positionMatrix) implements LevelRenderContext, SceneContext
{
    static SceneViewContext capture(SceneContext frame, Position pose)
    {
        LevelRenderContext context = (LevelRenderContext) frame.nativeContext();
        SceneViewCamera camera = new SceneViewCamera();

        camera.configure(pose);

        return new SceneViewContext(context, new PoseStack(), camera,
            new Matrix4f(ShaderDrawScope.readProjection()),
            new Matrix4f(context.poseStack() == null ? new Matrix4f() : context.poseStack().last().pose()));
    }

    public static SceneViewContext wrap(LevelRenderContext context)
    {
        return new SceneViewContext(context, context.poseStack(), Minecraft.getInstance().gameRenderer.getMainCamera(),
            new Matrix4f(ShaderDrawScope.readProjection()),
            new Matrix4f(context.poseStack() == null ? new Matrix4f() : context.poseStack().last().pose()));
    }

    @Override
    public LevelRenderer levelRenderer()
    {
        return this.delegate.levelRenderer();
    }

    @Override
    public LevelRenderState levelState()
    {
        return this.delegate.levelState();
    }

    @Override
    public ChunkSectionsToRender sectionsToRender()
    {
        return this.delegate.sectionsToRender();
    }

    @Override
    public SubmitNodeCollector submitNodeCollector()
    {
        return this.delegate.submitNodeCollector();
    }

    @Override
    public PoseStack poseStack()
    {
        return this.poseStack;
    }

    @Override
    public GameRenderer gameRenderer()
    {
        return this.delegate.gameRenderer();
    }

    @Override
    public MultiBufferSource.BufferSource bufferSource()
    {
        return this.delegate.bufferSource();
    }

    public PoseStack matrixStack()
    {
        return this.poseStack;
    }

    @Override
    public Object nativeContext()
    {
        return this;
    }

    @Override
    public float delta()
    {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }
}
