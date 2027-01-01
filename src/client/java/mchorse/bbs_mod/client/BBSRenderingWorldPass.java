package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.camera.controller.PlayCameraController;
import mchorse.bbs_mod.client.hud.HotbarRenderer;
import mchorse.bbs_mod.client.hud.ScreenOverlayRenderer;
import mchorse.bbs_mod.collab.coop.CoopSessionClient;
import mchorse.bbs_mod.effects.color.render.ModelGlowRenderer;
import mchorse.bbs_mod.film.pov.depth.PovHandDepth;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.renderers.mob.BoatMaskQueue;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.modifiers.ModifierProfiler;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.effects.UIEffectsRenderer;
import mchorse.bbs_mod.ui.film.views.FilmSceneAdapter;
import mchorse.bbs_mod.ui.film.views.MatteCapture;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.TimeUtilsClient;
import mchorse.bbs_mod.utils.VideoRecorder;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.iris.ShaderCurves;
import mchorse.bbs_mod.utils.pose.Transform;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.impl.client.rendering.WorldRenderContextImpl;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;

import org.lwjgl.opengl.GL11;

import org.slf4j.Logger;

/**
 * Orchestrates world-render hooks, HUD overlays, entity lighting helpers,
 * and render-state restoration for {@link BBSRendering}.
 */
final class BBSRenderingWorldPass
{
    private static final Vector3f WORLD_LEVEL_LIGHT_0 = new Vector3f(0.2F, 1.0F, -0.7F).normalize();
    private static final Vector3f WORLD_LEVEL_LIGHT_1 = new Vector3f(-0.2F, 1.0F, 0.7F).normalize();
    private static final Matrix4f IDENTITY_VIEW = new Matrix4f();
    private static final Matrix4f worldDiffuseView = new Matrix4f();
    private static final Logger LOGGER = LogUtils.getLogger();

    private BBSRenderingWorldPass()
    {}

    static void onWorldRenderBegin(BBSRenderingFramebuffer fb)
    {
        ShaderCurves.endFrame();

        Minecraft mc = Minecraft.getInstance();

        BBSModClient.getFilms().startRenderFrame(mc.getFrameTime());

        UIBaseMenu menu = UIScreen.getCurrentMenu();

        if (menu != null)
        {
            menu.startRenderFrame(mc.getFrameTime());
        }

        BBSModClient.getSoftTransparency().getScheduler().onWorldRenderBegin();

        BBSRendering.renderingWorld = true;

        if (!fb.isCustomSize())
        {
            return;
        }

        fb.toggleFramebuffer(true);
    }

    static void onWorldRenderEnd(BBSRenderingFramebuffer fb, UIEffectsRenderer effectsRenderer)
    {
        ShaderCurves.endFrame();

        String profile = ModifierProfiler.endFrame(System.nanoTime());

        if (profile != null)
        {
            LOGGER.info(profile);
        }

        Minecraft mc = Minecraft.getInstance();

        BBSModClient.getSoftTransparency().getScheduler().onWorldRenderEnd();

        MatteCapture matte = BBSModClient.getVideoRecorder().getMatte();

        if (matte.isOpen())
        {
            /* It puts the effects by itself, each one where it belongs */
            matte.compose(() -> renderScreenOverlays(mc));
            BBSRendering.renderingWorld = false;

            return;
        }

        if (BBSModClient.getCameraController().getCurrent() instanceof PlayCameraController controller)
        {
            GuiGraphics drawContext = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            Batcher2D batcher = new Batcher2D(drawContext);

            effectsRenderer.renderEffects(batcher.getContext().pose(), batcher, controller.getContext());
            ScreenOverlayRenderer.render(batcher.getContext().pose(), batcher, controller.getContext(), HotbarRenderer.resolveFilm(controller.getContext()));
        }

        if (!fb.isCustomSize())
        {
            worldDiffuseView.identity();
            BBSRendering.renderingWorld = false;

            return;
        }

        UIBaseMenu currentMenu = UIScreen.getCurrentMenu();

        if (currentMenu instanceof UIDashboard dashboard && dashboard.getPanels().panel instanceof UIFilmPanel panel)
        {
            effectsRenderer.renderEffects(currentMenu.context.batcher.getContext().pose(), currentMenu.context.batcher, panel.getRunner().getContext());
            ScreenOverlayRenderer.render(currentMenu.context.batcher.getContext().pose(), currentMenu.context.batcher, panel.getRunner().getContext(), panel.getData());
        }

        worldDiffuseView.identity();
        BBSRendering.renderingWorld = false;
    }

    /** The subtitles, the pictures and the HUD of the film that is being seen. */
    private static void renderScreenOverlays(Minecraft mc)
    {
        Batcher2D batcher = new Batcher2D(new GuiGraphics(mc, mc.renderBuffers().bufferSource()));
        PoseStack matrices = batcher.getContext().pose();

        if (BBSModClient.getCameraController().getCurrent() instanceof PlayCameraController controller)
        {
            ScreenOverlayRenderer.render(matrices, batcher, controller.getContext(), HotbarRenderer.resolveFilm(controller.getContext()));
        }
        else if (UIScreen.getCurrentMenu() instanceof UIDashboard dashboard && dashboard.getPanels().panel instanceof UIFilmPanel panel)
        {
            ScreenOverlayRenderer.render(matrices, batcher, panel.getRunner().getContext(), panel.getData());
        }

        batcher.flush();
    }

    static ClipContext resolveActiveEffectsContext()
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

    static void onWorldGeometryComplete(UIEffectsRenderer effectsRenderer)
    {
        effectsRenderer.captureSceneDepth(resolveActiveEffectsContext());
        ModelGlowRenderer.get().finishWorld();
        ModelOutlineRenderer.get().finishWorld();
    }

    static void onRenderChunkLayer(PoseStack stack, UIEffectsRenderer effectsRenderer)
    {
        WorldRenderContextImpl worldRenderContext = new WorldRenderContextImpl();
        Minecraft mc = Minecraft.getInstance();

        worldRenderContext.prepare(
            mc.levelRenderer, stack, mc.getFrameTime(), mc.getFrameTimeNs(), false,
            mc.gameRenderer.getMainCamera(), mc.gameRenderer, mc.gameRenderer.lightTexture(),
            RenderSystem.getProjectionMatrix(), mc.renderBuffers().bufferSource(), null, false, mc.level
        );

        if (BBSRendering.isIrisShadersEnabled())
        {
            renderCoolStuff(worldRenderContext, effectsRenderer);
        }
    }

    static void renderHud(GuiGraphics drawContext, float tickDelta)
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
            int screenW = drawContext.guiWidth();
            boolean hasReplayRecorder = BBSModClient.getFilms().getRecorder() != null;
            int videoY = hasReplayRecorder ? 28 : 6;

            if (BBSModClient.isVideoExportDelayPending())
            {
                int countdown = Math.max(0, (int) Math.ceil(BBSModClient.getVideoExportDelayRemainingMs() / 50D));

                renderRecordingTimerOverlayCentered(batcher2D, TimeUtilsClient.formatTime(countdown), screenW, videoY, true);
            }
            else if (videoRecorder.isRecording())
            {
                int count = videoRecorder.getCounter();
                String label = UIKeys.FILM_VIDEO_RECORDING.format(
                    TimeUtilsClient.formatTime(count * 20D / BBSRendering.getVideoFrameRate()),
                    BBSModClient.getKeyRecordVideo().getTranslatedKeyMessage().getString()
                ).get();

                renderRecordingTimerOverlayCentered(batcher2D, label, screenW, videoY, false);
            }
        }

        if (BBSSettings.replayHud.get() && UIScreen.getCurrentMenu() == null)
        {
            ReplayHudRenderer.render(drawContext, batcher2D, 0);
        }
    }

    static void renderRecordingTimerOverlayCentered(Batcher2D batcher2D, String label, int screenWidth, int y, boolean countdown)
    {
        int cardW = measureRecordingTimerWidth(batcher2D, label);
        int x = Math.max(6, (screenWidth - cardW) / 2);

        renderRecordingTimerOverlay(batcher2D, label, x, y, countdown);
    }

    static void renderRecordingTimerOverlay(Batcher2D batcher2D, String label, int x, int y)
    {
        renderRecordingTimerOverlay(batcher2D, label, x, y, false);
    }

    static void renderRecordingTimerOverlay(Batcher2D batcher2D, String label, int x, int y, boolean countdown)
    {
        int cardW = measureRecordingTimerWidth(batcher2D, label);
        int cardH = 18;
        int accentRgb = countdown ? 0x00F0A830 : 0x00E84040;
        int accent = Colors.A100 | accentRgb;

        /* Subtle breathing pulse on the recording dot */
        float pulse = countdown ? 1F : (0.55F + 0.45F * (float) Math.sin(System.currentTimeMillis() / 220D));
        int dotAlpha = Math.round(pulse * 255F) << 24;

        batcher2D.dropShadow(x, y, x + cardW, y + cardH, 5, 0x55000000, 0x00000000);
        batcher2D.gradientVBox(x, y, x + cardW, y + cardH, 0xD8151924, 0xE60B0E15);
        batcher2D.outline(x, y, x + cardW, y + cardH, 0x3AFFFFFF);
        batcher2D.box(x, y, x + 2, y + cardH, accent);

        /* Crisp circular indicator dot + centered label */
        batcher2D.icon(Icons.SPHERE, dotAlpha | accentRgb, x + 11, y + cardH / 2, 0.5F, 0.5F);
        batcher2D.textShadow(label, x + 21, y + (cardH - batcher2D.getFont().getHeight()) / 2 + 1, Colors.WHITE);
    }

    private static int measureRecordingTimerWidth(Batcher2D batcher2D, String label)
    {
        return 21 + batcher2D.getFont().getWidth(label) + 8;
    }

    static void renderCoolStuff(WorldRenderContext worldRenderContext, UIEffectsRenderer effectsRenderer)
    {
        if (BBSRendering.isIrisShadowPass())
        {
            renderCoolStuffBody(worldRenderContext, effectsRenderer);

            return;
        }

        try (RenderPassState state = new RenderPassState())
        {
            renderCoolStuffBody(worldRenderContext, effectsRenderer);
        }
    }

    static void prepareVanillaEntityLighting()
    {
        Minecraft client = Minecraft.getInstance();

        if (client == null || client.gameRenderer == null)
        {
            return;
        }

        setupMatchingWorldDiffuseLighting();
        client.gameRenderer.lightTexture().turnOnLightLayer();
        client.gameRenderer.overlayTexture().setupOverlayColor();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
    }

    static void restoreWorldRenderState()
    {
        RenderSystem.depthMask(true);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        GL11.glPolygonOffset(0F, 0F);
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
        CustomVertexConsumerProvider.clearRunnables();

        Minecraft client = Minecraft.getInstance();

        if (client != null && client.gameRenderer != null)
        {
            client.gameRenderer.lightTexture().turnOnLightLayer();
            client.gameRenderer.overlayTexture().setupOverlayColor();
        }
    }

    static void setWorldDiffuseViewMatrix(Matrix4f view)
    {
        if (view == null)
        {
            worldDiffuseView.identity();
        }
        else
        {
            worldDiffuseView.set(view);
        }
    }

    /** @return how the camera of the world that is being drawn is turned; it is not to be changed */
    static Matrix4f getWorldView()
    {
        return worldDiffuseView;
    }

    static void setupWorldLevelDiffuseLighting()
    {
        setupWorldLevelDiffuseLighting(BBSRendering.isRenderingOffscreen() ? IDENTITY_VIEW : worldDiffuseView);
    }

    static void setupWorldLevelDiffuseLighting(Matrix4f view)
    {
        RenderSystem.setupLevelDiffuseLighting(WORLD_LEVEL_LIGHT_0, WORLD_LEVEL_LIGHT_1, view == null ? IDENTITY_VIEW : view);
    }

    static void setupMatchingWorldDiffuseLighting()
    {
        setupMatchingWorldDiffuseLighting(BBSRendering.isRenderingOffscreen() ? IDENTITY_VIEW : worldDiffuseView);
    }

    static void setupMatchingLocalDiffuseLighting()
    {
        setupMatchingWorldDiffuseLighting(IDENTITY_VIEW);
    }

    static void setupMatchingWorldDiffuseLighting(Matrix4f view)
    {
        Minecraft client = Minecraft.getInstance();
        Matrix4f matrix = view == null ? IDENTITY_VIEW : view;

        if (client != null && client.level != null && client.level.effects().constantAmbientLight())
        {
            Lighting.setupNetherLevel(matrix);

            return;
        }

        setupWorldLevelDiffuseLighting(matrix);
    }

    static int resolveEntityBlockLight(IEntity entity, int fallback)
    {
        if (entity == null || entity.getWorld() == null)
        {
            return fallback;
        }

        BlockPos pos = BlockPos.containing(entity.getX(), entity.getY(), entity.getZ());

        return LevelRenderer.getLightColor(entity.getWorld(), pos);
    }

    static int resolveModelBlockLight(ModelBlockEntity entity)
    {
        if (entity == null || entity.getLevel() == null)
        {
            return LightTexture.FULL_BRIGHT;
        }

        /* Without local lighting the light is the one of the block, however far the form is moved */
        if (!entity.getProperties().isLocalLighting())
        {
            return LevelRenderer.getLightColor(entity.getLevel(), entity.getBlockPos());
        }

        Transform transform = entity.getProperties().getTransform();
        BlockPos pos = entity.getBlockPos().offset((int) transform.translate.x, (int) transform.translate.y, (int) transform.translate.z);

        return LevelRenderer.getLightColor(entity.getLevel(), pos);
    }

    private static void renderCoolStuffBody(WorldRenderContext worldRenderContext, UIEffectsRenderer effectsRenderer)
    {
        if (SecondarySceneRenderer.get().isRendering())
        {
            if (!BBSRendering.isIrisShadersEnabled())
            {
                RenderBackend.bindFramebuffer(SecondarySceneRenderer.get().getActiveTarget());
            }

            SecondarySceneRenderer.get().renderScene(FilmSceneAdapter.wrap(worldRenderContext));

            return;
        }

        if (BBSRendering.isIrisShadersEnabled() && !BBSRendering.isIrisShadowPass())
        {
            effectsRenderer.captureTerrainDepth(resolveActiveEffectsContext());
        }

        PovHandDepth depth = PovHandDepth.of(Minecraft.getInstance().gameRenderer);
        boolean captureDepth = depth.isActive() && !BBSRendering.isIrisShadowPass() && !BBSRendering.isRenderingOffscreen();

        if (captureDepth)
        {
            if (worldRenderContext.consumers() instanceof MultiBufferSource.BufferSource immediate)
            {
                immediate.endBatch();
            }

            depth.captureWorld();
        }

        /* The editor, the playing films and the recording each draw their forms: the water masks of the boats wait for all of them */
        BoatMaskQueue.begin();

        try
        {
            if (Minecraft.getInstance().screen instanceof UIScreen screen)
            {
                screen.renderInWorld(worldRenderContext);
            }

            BBSModClient.getFilms().render(worldRenderContext);
        }
        finally
        {
            BoatMaskQueue.flush();

            /* Under Iris, onRenderChunkLayer bakes camera rotation into PoseStack while
             * RenderSystem's ModelView is identity; flush queued replay shadows/layers before
             * returning to LevelRenderer so they are not double-rotated later. */
            boolean flushIrisEntities = BBSRendering.isIrisShadersEnabled() && !BBSRendering.isIrisShadowPass();

            if ((captureDepth || flushIrisEntities)
                && worldRenderContext.consumers() instanceof MultiBufferSource.BufferSource immediate)
            {
                immediate.endBatch();
            }

            if (captureDepth)
            {
                depth.captureReplays();
            }
        }
    }
}
