package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.window.SceneContext;
import mchorse.bbs_mod.graphics.window.SceneRenderBackend;
import mchorse.bbs_mod.platform.Poses;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Gizmo;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;

import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderTarget;

import org.lwjgl.opengl.GL11;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Renders requested perspectives after film preparation, before the primary world pass.
 */
public final class SecondarySceneRenderer implements AutoCloseable
{
    public interface Host
    {
        SecondarySceneRenderer bbs$getSecondaryViews();
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("BBS secondary views");

    private static final float NEAR = 0.05F;

    private final List<SecondarySceneView> views = new ArrayList<>();
    private final SceneViewCamera camera = new SceneViewCamera();
    private SecondarySceneView active;
    private SceneInteractionScope interaction;
    private FreeViewInteraction editing;
    private UIContext primaryEditingContext;
    private Object shaderPipeline;
    private SceneViewContext primaryFrame;
    private Consumer<SceneContext> primaryOverlay;

    public static SecondarySceneRenderer get()
    {
        return ((Host) Minecraft.getInstance().gameRenderer).bbs$getSecondaryViews();
    }

    public SceneInteractionScope getInteraction()
    {
        return this.interaction;
    }

    void setInteraction(SceneInteractionScope interaction)
    {
        this.interaction = interaction;
    }

    public boolean isEditingSecondary()
    {
        return this.editing != null;
    }

    public void setPrimaryEditingContext(UIContext context)
    {
        this.primaryEditingContext = context;
    }

    public UIContext getPrimaryEditingContext()
    {
        return this.editing == null && this.interaction == null && Gizmo.INSTANCE.getTrackedGesture() != null
            ? this.primaryEditingContext : null;
    }

    void setEditing(FreeViewInteraction editing)
    {
        this.editing = editing;
    }

    boolean ownsEditing(FreeViewInteraction editing)
    {
        return this.editing == editing;
    }

    public SecondarySceneView openSecondaryView()
    {
        SecondarySceneView view = new SecondarySceneView(this);

        this.views.add(view);

        return view;
    }

    /** The programs the chunks are drawn with in the view of this moment, or {@code null} when they are the ones of its pipeline. */
    public Object getActiveTerrainPrograms()
    {
        return this.shaderPipeline == null ? null : this.active.shaders.terrain.getPrograms();
    }

    public boolean isRendering()
    {
        return this.active != null;
    }

    /** Whether an orthographic view is being drawn. */
    public boolean isFlat()
    {
        return this.active != null && this.active.flat > 0F;
    }

    public RenderTarget getActiveTarget()
    {
        return this.active == null ? null : this.active.framebuffer;
    }

    public Camera getActiveCamera()
    {
        return this.active == null ? null : this.camera;
    }

    public Object getActiveShaderPipeline()
    {
        return this.shaderPipeline;
    }

    public void renderScene(SceneContext context)
    {
        if (this.active != null && this.active.scene != null)
        {
            this.active.scene.accept(context);

            if (this.active.overlay != null && !BBSRendering.isIrisShadowPass())
            {
                this.active.frame = SceneViewContext.capture(context, this.active.pose);
            }
        }
    }

    public void capturePrimaryOverlay(SceneContext context, Position pose, Consumer<SceneContext> overlay)
    {
        if (!this.isRendering() && !BBSRendering.isIrisShadowPass())
        {
            this.primaryFrame = SceneViewContext.capture(context, pose);
            this.primaryOverlay = overlay;
        }
    }

    public void renderPrimaryOverlay()
    {
        if (this.primaryFrame != null && this.primaryOverlay != null)
        {
            this.renderOverlay(RenderBackend.mainFramebuffer(), this.primaryFrame, this.primaryOverlay);
            this.primaryFrame = null;
            this.primaryOverlay = null;
        }
    }

    public void renderRequested()
    {
        if (Gizmo.INSTANCE.getTrackedGesture() == null)
        {
            this.primaryEditingContext = null;
        }

        this.primaryFrame = null;
        this.primaryOverlay = null;

        Minecraft client = Minecraft.getInstance();

        if (client.level == null || client.player == null || client.gameMode == null)
        {
            this.close();

            return;
        }

        long now = System.nanoTime();

        for (SecondarySceneView view : List.copyOf(this.views))
        {
            if (!view.budget.isDue(now, view.requestedAt, view.fps))
            {
                continue;
            }

            if (BBSModClient.getVideoRecorder().isRecording())
            {
                view.setStatus(SecondarySceneView.Status.RECORDING_SUSPENDED);

                continue;
            }

            long start = System.nanoTime();

            try
            {
                this.draw(view, client, null);
                view.completed(now, System.nanoTime() - start);
            }
            catch (RuntimeException failure)
            {
                view.suspend();
                view.setStatus(SecondarySceneView.Status.FAILED);
                LOGGER.error("Secondary scene rendering failed", failure);
            }
        }
    }

    /**
     * Draws a view at once, also while a video is recorded.
     *
     * @param after what is done with it while it is still the one being drawn to
     */
    void renderNow(SecondarySceneView view, Position pose, int width, int height, Consumer<SceneContext> scene, Runnable after)
    {
        long start = System.nanoTime();

        view.requestFrame(pose, width, height, 60, scene);
        /* A video can be larger than what a view may ask for */
        view.width = width;
        view.height = height;

        if (view.getStatus() == SecondarySceneView.Status.CLOSED)
        {
            throw new IllegalStateException("The view is closed");
        }

        this.draw(view, Minecraft.getInstance(), after);
        view.completed(start, System.nanoTime() - start);
    }

    private void draw(SecondarySceneView view, Minecraft client, Runnable after)
    {
        try (SceneViewState state = new SceneViewState())
        {
            this.renderView(view, client);

            if (after != null)
            {
                after.run();
            }
        }
        finally
        {
            this.active = null;

            if (this.shaderPipeline != null)
            {
                view.shaders.restore();
                this.shaderPipeline = null;
            }
        }
    }

    private void renderView(SecondarySceneView view, Minecraft client)
    {
        if (view.framebuffer == null)
        {
            view.framebuffer = RenderBackend.framebuffer(view.width, view.height);
        }
        else if (view.framebuffer.width != view.width || view.framebuffer.height != view.height)
        {
            RenderBackend.resize(view.framebuffer, view.width, view.height);
        }

        this.active = view;
        view.frame = null;

        if (BBSRendering.isIrisShadersEnabled())
        {
            /* Iris must capture this view's depth attachment, not the primary target's version. */
            if (view.shaders == null)
            {
                view.shaders = new SceneShaderPipeline(view.plain);
            }

            this.shaderPipeline = view.shaders.prepare();
        }

        this.camera.configure(view.pose);

        float aspect = (float) view.width / view.height;
        float far = client.options.renderDistance().get() * 32F;
        Matrix4f projection = view.flat > 0F ? FlatView.getProjection(view.pose.angle.fov, aspect, view.flat, NEAR, far)
            : RenderBackend.perspective((float) Math.toRadians(view.pose.angle.fov), aspect, NEAR, far);
        Matrix4f modelView = SceneRenderBackend.cameraView(this.camera, view.pose.angle.roll);

        if (view.lens != null)
        {
            projection = new Matrix4f(view.lens.projection());
            modelView = new Matrix4f(view.lens.view());
        }

        RenderBackend.disableScissor();
        RenderBackend.clear(view.framebuffer, 0.1F, 0.15F, 0.2F, 1F);
        RenderBackend.bindFramebuffer(view.framebuffer);
        RenderBackend.projection(projection, false);
        RenderBackend.modelView(new Matrix4f());
        RenderBackend.applyModelView();
        RenderBackend.enableDepthTest();
        RenderBackend.depthFunc(GL11.GL_LEQUAL);
        RenderBackend.depthMask(true);
        SceneRenderBackend.frustum(this.camera, modelView, projection);

        if (view.flat > 0F)
        {
            SceneRenderBackend.renderParallelWorld(this.camera, modelView, projection);
        }
        else
        {
            SceneRenderBackend.renderWorld(this.camera, modelView, projection);
        }

        if (view.overlay != null && view.frame != null)
        {
            this.renderOverlay(view.framebuffer, view.frame, view.overlay);
        }
    }

    private void renderOverlay(RenderTarget target, SceneViewContext frame, Consumer<SceneContext> overlay)
    {
        frame.matrixStack().pushPose();

        try (SceneViewState state = new SceneViewState())
        {
            /* Editor guides stay outside shader post-processing and temporal history. */
            Poses.mul(frame.matrixStack(), frame.positionMatrix());
            RenderBackend.bindFramebuffer(target);
            RenderBackend.projection(frame.projectionMatrix(), false);
            RenderBackend.modelView(new Matrix4f());
            RenderBackend.applyModelView();
            overlay.accept(frame);
        }
        finally
        {
            frame.matrixStack().popPose();
        }
    }

    public void invalidateShaderPipelines()
    {
        for (SecondarySceneView view : this.views)
        {
            if (view.shaders != null)
            {
                view.shaders.close();
                view.shaders = null;
            }
        }
    }

    void release(SecondarySceneView view)
    {
        this.views.remove(view);
    }

    @Override
    public void close()
    {
        this.primaryEditingContext = null;
        this.primaryFrame = null;
        this.primaryOverlay = null;

        for (SecondarySceneView view : List.copyOf(this.views))
        {
            view.close();
        }
    }
}
