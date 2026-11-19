package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.events.ModelBlockEntityUpdateCallback;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.camera.clips.misc.CurveClip;
import mchorse.bbs_mod.camera.controller.CameraWorkCameraController;
import mchorse.bbs_mod.camera.controller.PlayCameraController;
import mchorse.bbs_mod.client.hud.HotbarRenderer;
import mchorse.bbs_mod.client.hud.ScreenOverlayRenderer;
import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.world.WorldControlHelper;
import mchorse.bbs_mod.collab.coop.CoopSessionClient;
import mchorse.bbs_mod.effects.color.render.ModelGlowRenderer;
import mchorse.bbs_mod.film.pov.depth.PovHandDepth;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.renderers.fluid.FluidDrawQueue;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.FormLighting;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.graphics.ProjectionCache;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.WorldRenderScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.mixin.client.GameRendererAccessor;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.effects.UIEffectsRenderer;
import mchorse.bbs_mod.ui.film.views.FilmPreviewCanvas;
import mchorse.bbs_mod.ui.film.views.FilmSceneAdapter;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.model_blocks.UIModelBlockEditorMenu;
import mchorse.bbs_mod.ui.morphing.UIMorphingPanel;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.TimeUtilsClient;
import mchorse.bbs_mod.utils.VideoRecorder;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.iris.IrisUtils;
import mchorse.bbs_mod.utils.iris.ShaderCurves;
import mchorse.bbs_mod.utils.pose.Transform;
import mchorse.bbs_mod.utils.sodium.SodiumUtils;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.impl.client.rendering.level.LevelRenderContextImpl;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.entity.BlockEntity;

import net.irisshaders.iris.uniforms.custom.cached.CachedUniform;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.MainTarget;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

import org.slf4j.Logger;

import java.io.File;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

public class BBSRendering
{
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final UIEffectsRenderer effectsRenderer = new UIEffectsRenderer();

    /**
     * Cached rendered model blocks
     */
    public static final Set<ModelBlockEntity> capturedModelBlocks = new HashSet<>();

    public static boolean canRender;

    public static boolean renderingWorld;
    public static int lastAction;

    public static final Matrix4f camera = new Matrix4f();

    private static boolean customSize;
    private static boolean iris;
    private static boolean sodium;
    private static boolean optifine;

    private static int width;
    private static int height;

    private static boolean toggleFramebuffer;
    private static RenderTarget framebuffer;
    private static RenderTarget clientFramebuffer;
    private static Texture texture;

    private static Runnable pendingExportResolutionAction;

    public static void deleteEffects()
    {
        effectsRenderer.delete();
    }

    public static int getMotionBlur()
    {
        return getMotionBlur(BBSSettings.videoSettings.frameRate.get(), getMotionBlurFactor());
    }

    public static int getMotionBlur(double fps, int target)
    {
        int i = 0;

        while (fps < target)
        {
            fps *= 2;

            i++;
        }

        return i;
    }

    public static int getMotionBlurFactor()
    {
        return getMotionBlurFactor(BBSSettings.videoSettings.motionBlur.get());
    }

    public static int getMotionBlurFactor(int integer)
    {
        return integer == 0 ? 0 : (int) Math.pow(2, 6 + integer);
    }

    public static int getVideoWidth()
    {
        return width == 0 ? BBSSettings.videoSettings.width.get() : width;
    }

    public static int getVideoHeight()
    {
        return height == 0 ? BBSSettings.videoSettings.height.get() : height;
    }

    public static int getVideoFrameRate()
    {
        int frameRate = BBSSettings.videoSettings.frameRate.get();

        return frameRate * (1 << getMotionBlur(frameRate, getMotionBlurFactor()));
    }

    public static File getVideoFolder()
    {
        File movies = BBSMod.getLocalPath("movies");
        String configured = BBSSettings.videoSettings.path.get();

        /* Java 25 treats new File("").isDirectory() as true (cwd). Skip blank paths. */
        if (configured != null && !configured.trim().isEmpty())
        {
            File exportPath = new File(configured.trim());

            if (exportPath.isDirectory())
            {
                movies = exportPath;
            }
        }

        movies.mkdirs();

        return movies.getAbsoluteFile();
    }

    public static boolean canReplaceFramebuffer()
    {
        return customSize && renderingWorld && !FilmPreviewCanvas.usesWindowTarget();
    }

    public static boolean hasPendingExportAction()
    {
        return pendingExportResolutionAction != null;
    }

    public static boolean isCustomSize()
    {
        return customSize;
    }

    public static void setCustomSize(boolean customSize)
    {
        setCustomSize(customSize, 0, 0);
    }

    public static void setCustomSize(boolean customSize, int w, int h)
    {
        LOGGER.debug("[BBS film] setCustomSize customSize={} w={} h={} (stored width/height will be {})",
            customSize, w, h, customSize ? w + "/" + h : "0/0");
        BBSRendering.customSize = customSize;

        width = !customSize ? 0 : w;
        height = !customSize ? 0 : h;

        if (!customSize)
        {
            resizeExtraFramebuffers();
        }
    }

    public static Texture getTexture()
    {
        if (texture == null)
        {
            texture = new Texture();
            texture.setFormat(TextureFormat.RGB_U8);
            texture.setFilter(GL11.GL_NEAREST);
        }

        return texture;
    }

    public static void startTick()
    {
        capturedModelBlocks.clear();
    }

    public static void setup()
    {
        iris = FabricLoader.getInstance().isModLoaded("iris");
        sodium = FabricLoader.getInstance().isModLoaded("sodium");
        optifine = FabricLoader.getInstance().isModLoaded("optifabric");

        ModelBlockEntityUpdateCallback.EVENT.register((entity) ->
        {
            if (entity.getLevel() != null && entity.getLevel().isClientSide())
            {
                capturedModelBlocks.add(entity);
            }
        });

        if (!iris)
        {
            return;
        }

        IrisUtils.setup();
    }

    /* Framebuffers */

    public static RenderTarget getFramebuffer()
    {
        return framebuffer;
    }

    public static void setupFramebuffer()
    {
        Window window = Minecraft.getInstance().getWindow();

        framebuffer = new MainTarget(window.getWidth(), window.getHeight());
    }

    public static void resizeExtraFramebuffers()
    {
        Set<RenderTarget> buffers = new HashSet<>();
        Minecraft mc = Minecraft.getInstance();

        buffers.add(mc.levelRenderer.entityOutlineTarget());
        buffers.add(mc.levelRenderer.translucentTarget());
        buffers.add(mc.levelRenderer.itemEntityTarget());
        buffers.add(mc.levelRenderer.particlesTarget());
        buffers.add(mc.levelRenderer.weatherTarget());
        buffers.add(mc.levelRenderer.cloudsTarget());

        for (RenderTarget buffer : buffers)
        {
            resizeFramebuffer(buffer);
        }
    }

    public static void resizeFramebuffer(RenderTarget framebuffer)
    {
        if (framebuffer == null)
        {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        int w = mc.getWindow().getWidth();
        int h = mc.getWindow().getHeight();

        if (framebuffer.width == w && framebuffer.height == h)
        {
            return;
        }

        framebuffer.resize(w, h);
    }

    public static void toggleFramebuffer(boolean toggleFramebuffer)
    {
        if (toggleFramebuffer == BBSRendering.toggleFramebuffer)
        {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        Window window = mc.getWindow();

        BBSRendering.toggleFramebuffer = toggleFramebuffer;

        if (toggleFramebuffer)
        {
            int w = mc.getWindow().getWidth();
            int h = mc.getWindow().getHeight();

            resizeExtraFramebuffers();

            if (framebuffer.width != w || framebuffer.height != h)
            {
                framebuffer.resize(w, h);
            }

            clientFramebuffer = mc.gameRenderer.mainRenderTarget();

            reassignFramebuffer(framebuffer);

            /* Switching targets is not a window resize. resizeExtraFramebuffers already
             * updates attachments whose dimensions changed, without rebuilding them every frame. */
        }
        else
        {
            reassignFramebuffer(clientFramebuffer);

            /* When a world preview panel is open, the UI draws the preview texture in its block; do not
             * blit our framebuffer to the full window or the preview would stretch to full screen. */
            UIBaseMenu currentMenu = UIScreen.getCurrentMenu();
            boolean previewPanelShowing = currentMenu instanceof UIModelBlockEditorMenu
                || currentMenu instanceof UIDashboard dashboard
                && (dashboard.getPanels().panel instanceof UIFilmPanel
                    || dashboard.getPanels().panel instanceof UIMorphingPanel);

            /* The frame presents the client's main target, which holds no world this frame. Copy it over
             * whenever no panel shows the preview itself, including while a panel enables the custom size
             * without a resolution yet; skipping it showed a black or stale frame when opening BBS. */
            if (!previewPanelShowing && framebuffer.getColorTexture() != null)
            {
                try (RenderPassState state = new RenderPassState())
                {
                    Framebuffer.blitMinecraft(framebuffer, clientFramebuffer);
                }
            }

            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(0);
        }
    }

    private static void reassignFramebuffer(RenderTarget framebuffer)
    {
        ((GameRendererAccessor) Minecraft.getInstance().gameRenderer).bbs$setMainRenderTarget(framebuffer);
    }

    /* Rendering */

    public static void onWorldRenderBegin()
    {
        Minecraft mc = Minecraft.getInstance();
        BBSModClient.getFilms().startRenderFrame(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));

        UIBaseMenu menu = UIScreen.getCurrentMenu();

        if (menu != null)
        {
            menu.startRenderFrame(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
        }

        BBSModClient.getSoftTransparency().getScheduler().onWorldRenderBegin();

        renderingWorld = true;

        if (!customSize)
        {
            return;
        }

        toggleFramebuffer(true);
    }

    public static void onWorldRenderEnd()
    {
        Minecraft mc = Minecraft.getInstance();

        /* Safety net: soft draws still queued at the end of the frame are drawn now. */
        BBSModClient.getSoftTransparency().getScheduler().onWorldRenderEnd();

        if (BBSModClient.getCameraController().getCurrent() instanceof PlayCameraController controller)
        {
            PoseStack stack = new PoseStack();
            Batcher2D batcher = new Batcher2D(null);

            try (RenderPassState state = new RenderPassState())
            {
                Framebuffer.bindMinecraft(mc.gameRenderer.mainRenderTarget());
                effectsRenderer.renderEffects(stack, batcher, controller.getContext());
                ScreenOverlayRenderer.render(stack, batcher, controller.getContext(), HotbarRenderer.resolveFilm(controller.getContext()));
            }
        }

        if (!customSize)
        {
            renderingWorld = false;

            return;
        }

        UIBaseMenu currentMenu = UIScreen.getCurrentMenu();

        if (currentMenu instanceof UIDashboard dashboard)
        {
            if (dashboard.getPanels().panel instanceof UIFilmPanel panel)
            {
                try (RenderPassState state = new RenderPassState())
                {
                    Framebuffer.bindMinecraft(mc.gameRenderer.mainRenderTarget());
                    effectsRenderer.renderEffects(new PoseStack(), currentMenu.context.batcher, panel.getRunner().getContext());
                    ScreenOverlayRenderer.render(new PoseStack(), currentMenu.context.batcher, panel.getRunner().getContext(), panel.getData());
                }
            }
        }

        renderingWorld = false;
    }

    private static ClipContext resolveActiveEffectsContext()
    {
        if (BBSModClient.getCameraController().getCurrent() instanceof PlayCameraController controller)
        {
            return controller.getContext();
        }

        UIBaseMenu currentMenu = UIScreen.getCurrentMenu();

        if (currentMenu instanceof UIDashboard dashboard && dashboard.getPanels().panel instanceof UIFilmPanel panel)
        {
            return panel.getRunner().getContext();
        }

        return null;
    }

    public static void onBeforeEntities()
    {
        try (WorldRenderScope scope = new WorldRenderScope())
        {
            effectsRenderer.captureTerrainDepth(resolveActiveEffectsContext());
        }
    }

    /** Runs after Iris final composition, before vanilla clears depth for the first-person hand. */
    public static void onWorldGeometryComplete()
    {
        try (RenderPassState state = new RenderPassState())
        {
            Framebuffer.bindMinecraft(Minecraft.getInstance().gameRenderer.mainRenderTarget());
            ModelGlowRenderer.get().finishWorld();
            ModelOutlineRenderer.get().finishWorld();
        }
    }

    public static void onRenderBeforeScreen()
    {
        try (RenderPassState state = new RenderPassState())
        {
            RenderTarget source = toggleFramebuffer ? framebuffer : Minecraft.getInstance().gameRenderer.mainRenderTarget();
            Texture texture = getTexture();
            VideoRecorder recorder = BBSModClient.getVideoRecorder();
            boolean resize = texture.width != source.width || texture.height != source.height;
            /* Only BBS menus, custom size rendering and video recording read the frame texture. */
            boolean copy = customSize || UIScreen.getCurrentMenu() != null || recorder.isRecording();

            if (resize || copy)
            {
                Framebuffer.bindMinecraft(source);
                GlStateManager._activeTexture(GL13.GL_TEXTURE0);
                texture.bind();
                if (resize)
                {
                    texture.setSize(source.width, source.height);
                }
                if (copy)
                {
                    GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, source.width, source.height);
                }
            }

            /* Read the completed scene while the native framebuffer is bound. */
            if (recorder.isRecording() && canRender)
            {
                recorder.recordFrame();
            }
        }

        toggleFramebuffer(false);

        if (pendingExportResolutionAction != null)
        {
            Runnable action = pendingExportResolutionAction;
            pendingExportResolutionAction = null;
            Minecraft.getInstance().execute(action);
        }
    }

    public static void scheduleAfterNextExportFrame(Runnable action)
    {
        pendingExportResolutionAction = action;
    }

    public static void onRenderChunkLayer(Matrix4f positionMatrix)
    {
    }

    public static void renderHud(GuiGraphicsExtractor drawContext, float tickDelta)
    {
        Batcher2D batcher2D = new Batcher2D(drawContext);
        VideoRecorder videoRecorder = BBSModClient.getVideoRecorder();

        BBSModClient.getFilms().renderHud(batcher2D, tickDelta);
        CoopSessionClient.pollPopupKeys();
        CoopSessionClient.update();

        if (UIScreen.getCurrentMenu() == null && CoopSessionClient.pendingInvite != null)
        {
            CoopSessionClient.renderPopup(batcher2D, drawContext.guiWidth(), drawContext.guiHeight());
        }

        if (BBSSettings.recordingOverlays.get() && UIScreen.getCurrentMenu() == null)
        {
            if (BBSModClient.isVideoExportDelayPending())
            {
                int countdown = Math.max(0, (int) Math.ceil(BBSModClient.getVideoExportDelayRemainingMs() / 50D));

                renderRecordingTimerOverlay(batcher2D, TimeUtilsClient.formatTime(countdown));
            }
            else if (videoRecorder.isRecording())
            {
                int count = videoRecorder.getCounter();
                String label = UIKeys.FILM_VIDEO_RECORDING.format(
                    TimeUtilsClient.formatTime(count * 20D / getVideoFrameRate()),
                    BBSModClient.getKeyRecordVideo().getTranslatedKeyMessage().getString()
                ).get();

                renderRecordingTimerOverlay(batcher2D, label);
            }
        }
    }

    public static void renderRecordingTimerOverlay(Batcher2D batcher2D, String label)
    {
        renderRecordingTimerOverlay(batcher2D, label, 5, 5);
    }

    public static void restoreGuiRenderState()
    {
        colorMask(true, true, true, true);
        GlStateManager._depthMask(true);
        GlStateManager._enableBlend(0);
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager._disableCull();
        GlStateManager._depthFunc(GL11.GL_ALWAYS);
        GL11.glPolygonOffset(0F, 0F);
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
    }

    public static void renderRecordingTimerOverlay(Batcher2D batcher2D, String label, int x, int y)
    {
        int iconX = x + 16;

        batcher2D.icon(Icons.SPHERE, Colors.RED | Colors.A100, iconX, y, 1F, 0F);
        batcher2D.textCard(label, iconX + 3, y + 4, Colors.WHITE, Colors.A50);
    }

    public static void renderCoolStuff(LevelRenderContext worldRenderContext)
    {
        if (isIrisShadowPass())
        {
            renderCoolStuffBody(worldRenderContext);

            return;
        }

        try (WorldRenderScope scope = new WorldRenderScope();
            FluidDrawQueue.Scope fluidScope = BBSModClient.getFluidDraws().open())
        {
            renderCoolStuffBody(worldRenderContext);
            fluidScope.flush();
        }
    }

    private static void renderCoolStuffBody(LevelRenderContext worldRenderContext)
    {
        /* Depth state is whatever the last engine pass left (with chroma terrain hidden, possibly
         * the previous frame's UI at GL_ALWAYS); replays must depth test against each other. */
        GlStateManager._enableDepthTest();
        GlStateManager._depthMask(true);
        DepthConvention.depthCloserOrEqual();

        if (worldRenderContext.poseStack() == null && worldRenderContext instanceof LevelRenderContextImpl impl)
        {
            /* Minecraft 1.21.4 and Iris shadow passes already install the view in
             * RenderSystem's model-view stack. Match the identity stack used for
             * vanilla entities so buffered geometry and VAOs apply it only once. */
            impl.setPoseStack(new PoseStack());
        }

        InverseView.set(new Matrix3f().rotation(Minecraft.getInstance().gameRenderer.mainCamera().rotation()));

        if (SecondarySceneRenderer.get().isRendering())
        {
            if (!isIrisShadersEnabled())
            {
                RenderBackend.bindFramebuffer(SecondarySceneRenderer.get().getActiveTarget());
            }

            SecondarySceneRenderer.get().renderScene(FilmSceneAdapter.wrap(worldRenderContext));

            return;
        }

        if (isIrisShadersEnabled() && !isIrisShadowPass())
        {
            effectsRenderer.captureTerrainDepth(resolveActiveEffectsContext());
        }

        PovHandDepth depth = PovHandDepth.of(Minecraft.getInstance().gameRenderer);
        boolean captureDepth = depth.isActive() && !isIrisShadowPass() && !isRenderingOffscreen();
        if (captureDepth)
        {
            depth.captureWorld();
        }
        try
        {
            if (Minecraft.getInstance().gui.screen() instanceof UIScreen screen)
            {
                screen.renderInWorld(worldRenderContext);
            }

            BBSModClient.getFilms().render(worldRenderContext);
        }
        finally
        {
            if (captureDepth)
            {
                    depth.captureReplays();
            }
        }

        if (!isIrisShadowPass())
        {
            /* Capture the target that received the replays, before later passes clear or replace its depth. */
            effectsRenderer.captureSceneDepth(resolveActiveEffectsContext());
        }
    }

    public static boolean isOptifinePresent()
    {
        return optifine;
    }

    public static boolean isIrisPresent()
    {
        return iris;
    }

    public static void toggleIrisShaders()
    {
        if (iris)
        {
            IrisUtils.toggleShaders();
        }
    }

    public static boolean isRenderingWorld()
    {
        return renderingWorld;
    }

    /**
     * Whether an Iris shader pack is currently active.
     *
     * <p>Prefer this (and {@link #isIrisShadowPass()}) over calling Iris APIs
     * directly from feature code â€” {@code BBSRendering} is the client Iris gate.</p>
     */
    public static boolean isIrisShadersEnabled()
    {
        if (!iris)
        {
            return false;
        }

        return IrisUtils.isShaderPackEnabled();
    }

    /**
     * Whether Iris is rendering a shadow pass.
     *
     * <p>Part of the {@link #isIrisShadersEnabled()} Iris gate surface on this class.</p>
     */
    public static boolean isIrisShadowPass()
    {
        if (!iris)
        {
            return false;
        }

        return IrisUtils.isShadowPass();
    }

    /**
     * Skip drawing a form during Iris shadow when the form disables {@code shaderShadow}.
     */
    public static boolean shouldSkipFormInShadowPass(boolean shaderShadowEnabled)
    {
        return !shaderShadowEnabled && isIrisShadowPass();
    }

    /** Vanilla level diffuse basis shared by morphs and editor previews. */
    public static void setupWorldLevelDiffuseLighting()
    {
        FormLighting.get().world();
    }

    /**
     * Same diffuse choice {@link LevelRenderer} uses before entities:
     * The native level uniform in darkened dimensions, otherwise the shared
     * {@link #setupWorldLevelDiffuseLighting()} basis.
     * Keeps model-block F7 world draws and editor UI previews on one lighting basis.
     */
    public static void setupMatchingWorldDiffuseLighting()
    {
        Minecraft client = Minecraft.getInstance();

        if (client != null && client.level != null && client.gameRenderer != null)
        {
            client.gameRenderer.lighting().setupFor(Lighting.Entry.LEVEL);
        }
    }

    /**
     * Block/sky lightmap at an entity position, or {@code fallback} when the entity has no world
     * (pure UI stubs). Used so form editor / model-block previews match F7 world shading.
     */
    public static int resolveEntityBlockLight(IEntity entity, int fallback)
    {
        if (entity == null || entity.getWorld() == null)
        {
            return fallback;
        }

        BlockPos pos = BlockPos.containing(entity.getX(), entity.getY(), entity.getZ());

        return LightCoordsUtil.getLightCoords(entity.getWorld(), pos);
    }

    /** World and editor previews sample the same position, including the model-block offset. */
    public static int resolveModelBlockLight(ModelBlockEntity entity)
    {
        if (entity == null || entity.getLevel() == null)
        {
            return LightTexture.pack(15, 15);
        }

        Transform transform = entity.getProperties().getTransform();
        BlockPos pos = entity.getBlockPos().offset((int) transform.translate.x, (int) transform.translate.y, (int) transform.translate.z);

        return LightCoordsUtil.getLightCoords(entity.getLevel(), pos);
    }

    /**
     * Prefer vanilla entity translucent shaders for world draws that need Iris or CPU geometry.
     * UI studios use the BBS shader on both paths so their lighting stays consistent.
     *
     * @param vaoRendered whether the model has a usable VAO path
     */
    public static boolean useIrisWorldEntityShader(boolean vaoRendered)
    {
        return isRenderingWorld() && (isIrisShadersEnabled() || !vaoRendered);
    }

    public static void trackTexture(Texture texture)
    {
        if (!iris)
        {
            return;
        }

        IrisUtils.trackTexture(texture);
    }

    public static void untrackTexture(Texture texture)
    {
        if (!iris)
        {
            return;
        }

        IrisUtils.untrackTexture(texture);
    }

    public static void clearTrackedTextures()
    {
        if (!iris)
        {
            return;
        }

        IrisUtils.clearTrackedTextures();
    }

    public static float[] calculateTangents(float[] t, float[] v, float[] n, float[] u)
    {
        if (!iris)
        {
            return t;
        }

        return IrisUtils.calculateTangents(t, v, n, u);
    }

    public static float[] calculateTangents(float[] v, float[] n, float[] u)
    {
        if (!iris)
        {
            return v;
        }

        return IrisUtils.calculateTangents(v, n, u);
    }

    public static void addUniforms(List<CachedUniform> list, Map<String, ShaderCurves.ShaderVariable> variableMap)
    {
        if (!iris)
        {
            return;
        }

        IrisUtils.addUniforms(list, variableMap);
    }

    public static List<String> getShadersSliderOptions()
    {
        if (!iris)
        {
            return Collections.emptyList();
        }

        return IrisUtils.getSliderProperties();
    }

    public static Map<String, String> getShadersLanguageMap(String language)
    {
        if (!iris)
        {
            return Collections.emptyMap();
        }

        return IrisUtils.getShadersLanguageMap(language);
    }

    /* Curves */

    public static float getSunPathRotationDegrees()
    {
        if (Minecraft.getInstance().isSameThread()
            && BBSModClient.getCameraController().getCurrent() instanceof CameraWorkCameraController controller)
        {
            Map<String, Double> values = CurveClip.getValues(controller.getContext());
            Double value = values.get(CurveClip.SUN_PATH_ROTATION);

            if (value == null) value = values.get(CurveClip.SHADER_CURVES_PREFIX + CurveClip.SUN_PATH_ROTATION);
            if (value != null && Double.isFinite(value)) return (float) (value % 360D);
        }

        return WorldControlHelper.getSunPathRotation();
    }

    public static Long getTimeOfDay()
    {
        if (!Minecraft.getInstance().isSameThread())
        {
            return null;
        }

        if (BBSModClient.getCameraController().getCurrent() instanceof CameraWorkCameraController controller)
        {
            Map<String, Double> values = CurveClip.getValues(controller.getContext());
            Double v = values != null ? values.get(ShaderCurves.SUN_ROTATION) : null;

            if (v != null)
            {
                return (long) (v * 1000L);
            }
        }

        return null;
    }

    public static Double getBrightness()
    {
        if (!Minecraft.getInstance().isSameThread())
        {
            return null;
        }

        if (BBSModClient.getCameraController().getCurrent() instanceof CameraWorkCameraController controller)
        {
            Map<String, Double> values = CurveClip.getValues(controller.getContext());
            Double v = values != null ? values.get(ShaderCurves.BRIGHTNESS) : null;

            if (v != null)
            {
                return v;
            }
        }

        Double worldGamma = WorldControlHelper.getGammaOverride();

        if (worldGamma != null)
        {
            return worldGamma;
        }

        return null;
    }

    public static Double getWeather()
    {
        if (!Minecraft.getInstance().isSameThread())
        {
            return null;
        }

        if (BBSModClient.getCameraController().getCurrent() instanceof CameraWorkCameraController controller)
        {
            Map<String, Double> values = CurveClip.getValues(controller.getContext());
            Double v = values != null ? values.get(ShaderCurves.WEATHER) : null;

            if (v != null)
            {
                return v;
            }
        }

        return null;
    }

    private static Double getChromaSkyValue(String id)
    {
        if (Minecraft.getInstance().isSameThread()
            && BBSModClient.getCameraController().getCurrent() instanceof CameraWorkCameraController controller)
        {
            Double value = CurveClip.getValues(controller.getContext()).get(id);
            if (value != null && Double.isFinite(value)) return value;
        }
        return null;
    }

    public static boolean isChromaSkyEnabled()
    {
        Double value = getChromaSkyValue(CurveClip.CHROMA_SKY_ENABLED);
        return value == null ? BBSSettings.chromaSkyEnabled.get() : value != 0D;
    }

    public static boolean isChromaSkyTerrain()
    {
        Double value = getChromaSkyValue(CurveClip.CHROMA_SKY_TERRAIN);
        return value == null ? BBSSettings.chromaSkyTerrain.get() : value != 0D;
    }

    public static boolean isChromaSkyClouds()
    {
        Double value = getChromaSkyValue(CurveClip.CHROMA_SKY_CLOUDS);
        return value == null ? BBSSettings.chromaSkyClouds.get() : value != 0D;
    }

    public static float getChromaSkyBillboard()
    {
        Double value = getChromaSkyValue(CurveClip.CHROMA_SKY_BILLBOARD);
        return value == null ? BBSSettings.chromaSkyBillboard.get() : (float) Math.clamp(value, 0D, 256D);
    }

    public static Integer getChromaSkyColorArgb()
    {
        if (!Minecraft.getInstance().isSameThread())
        {
            return null;
        }

        if (BBSModClient.getCameraController().getCurrent() instanceof CameraWorkCameraController controller)
        {
            Map<String, Integer> values = CurveClip.getColorValues(controller.getContext());

            if (values != null)
            {
                return values.get(CurveClip.CHROMA_SKY_COLOR);
            }
        }

        return null;
    }

    public static Function<VertexConsumer, VertexConsumer> getColorConsumer(Color color)
    {
        if (sodium)
        {
            return (b) -> SodiumUtils.createVertexBuffer(b, color);
        }

        return (b) -> new RecolorVertexConsumer(b, color);
    }

    public static void setProjectionMatrix(Matrix4f matrix, ProjectionType projectionType)
    {
        if (RenderSystem.getDynamicUniforms() != null && matrix != null)
        {
            /* Each nested viewport needs its own immutable slice until the frame completes. */
            GpuBufferSlice slice = RenderSystem.getDynamicUniforms().writeTransform(matrix,
                new Vector4f(1F), new Vector3f(), new Matrix4f());

            ProjectionCache.recordTransient(slice, matrix);
            RenderSystem.setProjectionMatrix(slice, projectionType);
        }
    }

    public static Matrix4f getProjectionMatrix()
    {
        return ShaderDrawScope.readProjection();
    }

    public static Matrix4f getModelViewMatrix()
    {
        return RenderSystem.getModelViewMatrixCopy();
    }

    public static void clearTextureUnit0()
    {
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(0);
    }

    public static void setupGuiEntityDiffuseLighting()
    {
        FormLighting.get().thumbnail();
    }


    public static GlProgram getEntityTranslucentProgram()
    {
        if (isIrisShadersEnabled() && isRenderingWorld() && !isRenderingOffscreen())
        {
            GlProgram shader = IrisUtils.getEntityProgram();
            if (shader != null)
            {
                return shader;
            }
        }
        return BBSShaders.getModel();
    }

    public static GlProgram getImmediateProgram(RenderPipeline pipeline)
    {
        if (isIrisWorldShadersEnabled() && !isRenderingOffscreen())
        {
            String path = pipeline.getLocation().getPath();
            if (pipeline == BBSShaders.modelPipeline || path.equals("pipeline/particle_shaders") || path.equals("pipeline/framebuffer"))
            {
                return getEntityTranslucentProgram();
            }
            if (path.startsWith("pipeline/draw_position_color"))
            {
                GlProgram shader = IrisUtils.getProgram(pipeline);
                if (shader != null)
                {
                    return shader;
                }
            }
            if (path.equals("pipeline/trail"))
            {
                GlProgram shader = IrisUtils.getTexturedProgram();
                if (shader != null)
                {
                    return shader;
                }
            }
            if (!BBSMod.MOD_ID.equals(pipeline.getLocation().getNamespace()))
            {
                /* Vanilla layers (text, blocks, mob features) used to reach Iris through their
                 * own render pass; immediate draws must pick the pack's program explicitly. */
                GlProgram shader = IrisUtils.getProgram(pipeline);
                if (shader != null)
                {
                    return shader;
                }
            }
        }
        return BBSShaders.getProgram(pipeline);
    }

    public static void prepareVanillaEntityLighting()
    {
        Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.LEVEL);
    }

    public static boolean isIrisWorldShadersEnabled()
    {
        return iris && renderingWorld && IrisUtils.shouldOverrideShaders();
    }

    public static void renderOffscreen(Runnable render)
    {
        FormRenderCommands.get().renderOffscreen(() ->
        {
            if (iris)
            {
                IrisUtils.renderOffscreen(render);
            }
            else
            {
                render.run();
            }
        });
    }

    public static boolean isRenderingOffscreen()
    {
        return FormRenderCommands.get().isOffscreen() || SecondarySceneRenderer.get().isRendering() || iris && IrisUtils.isRenderingOffscreen();
    }

    public static void setMainBound(boolean bound)
    {
        if (iris)
        {
            IrisUtils.setMainBound(bound);
        }
    }

    public static boolean isIrisLoaded()
    {
        return iris;
    }

    public static boolean shouldHideChromaBlockEntity(BlockEntity blockEntity)
    {
        return getChromaSkyColorArgb() != null;
    }

    public static void colorMask(boolean red, boolean green, boolean blue, boolean alpha)
    {
        int mask = (red ? ColorTargetState.WRITE_RED : 0) | (green ? ColorTargetState.WRITE_GREEN : 0) | (blue ? ColorTargetState.WRITE_BLUE : 0) | (alpha ? ColorTargetState.WRITE_ALPHA : 0);
        GlStateManager._colorMask(mask);
    }
}
