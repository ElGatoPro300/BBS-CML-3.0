package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.LevelRenderContexts;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.window.SceneContext;

import net.fabricmc.fabric.api.client.rendering.v1.level.AbstractLevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelTerrainRenderContext;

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
    AbstractLevelRenderContext delegate,
    PoseStack poseStack,
    Camera camera,
    Matrix4f projectionMatrix,
    Matrix4f positionMatrix) implements LevelSubmitContext, LevelTerrainRenderContext, SceneContext
{
    static SceneViewContext capture(SceneContext frame, Position pose)
    {
        AbstractLevelRenderContext context = (AbstractLevelRenderContext) frame.nativeContext();
        SceneViewCamera camera = new SceneViewCamera();

        camera.configure(pose);
        camera.rotation().set(frame.camera().rotation());

        return new SceneViewContext(context, new PoseStack(), camera,
            new Matrix4f(frame.projectionMatrix()), new Matrix4f(frame.positionMatrix()));
    }

    public static SceneViewContext wrap(AbstractLevelRenderContext context)
    {
        /* The world renderer puts the camera view on RenderSystem, outside Fabric's entity matrices. */
        return new SceneViewContext(context, LevelRenderContexts.poseStack(context), Minecraft.getInstance().gameRenderer.getMainCamera(),
            new Matrix4f(ShaderDrawScope.readProjection()), new Matrix4f(BBSRendering.getModelViewMatrix()));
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
        return this.delegate instanceof LevelTerrainRenderContext terrain ? terrain.sectionsToRender() : null;
    }

    @Override
    public SubmitNodeCollector submitNodeCollector()
    {
        return this.delegate instanceof LevelSubmitContext submit ? submit.submitNodeCollector() : null;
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
    public MultiBufferSource consumers()
    {
        return FormUtilsClient.getProvider();
    }

    @Override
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

    @Override
    public float deltaUnfrozen()
    {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
    }

    @Override
    public Matrix4f view()
    {
        return this.poseStack == null ? this.positionMatrix : new Matrix4f(this.positionMatrix).mul(this.poseStack.last().pose());
    }
}
