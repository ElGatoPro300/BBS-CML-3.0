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
import mchorse.bbs_mod.graphics.FormLighting;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.WorldRenderScope;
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

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.impl.client.rendering.world.WorldRenderContextImpl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.dimension.DimensionType;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.opengl.GlStateManager;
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
    private static final Logger LOGGER = LogUtils.getLogger();

    private BBSRenderingWorldPass()
    {}

    static void onWorldRenderBegin(BBSRenderingFramebuffer fb)
    {
        ShaderCurves.endFrame();

        MinecraftClient mc = MinecraftClient.getInstance();

        BBSModClient.getFilms().startRenderFrame(mc.getRenderTickCounter().getTickProgress(false));

        UIBaseMenu menu = UIScreen.getCurrentMenu();

        if (menu != null)
        {
            menu.startRenderFrame(mc.getRenderTickCounter().getTickProgress(false));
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

        MinecraftClient mc = MinecraftClient.getInstance();

        BBSModClient.getSoftTransparency().getScheduler().onWorldRenderEnd();

        MatteCapture matte = BBSModClient.getVideoRecorder().getMatte();

        if (matte.isOpen())
        {
            /* It puts the effects by itself, each one where it belongs */
            matte.compose(() -> renderScreenOverlays());
            BBSRendering.renderingWorld = false;

            return;
        }

        if (BBSModClient.getCameraController().getCurrent() instanceof PlayCameraController controller)
        {
            MatrixStack stack = new MatrixStack();
            Batcher2D batcher = new Batcher2D(null);

            try (RenderPassState state = new RenderPassState())
            {
                Framebuffer.bindMinecraft(mc.getFramebuffer());
                effectsRenderer.renderEffects(stack, batcher, controller.getContext());
                ScreenOverlayRenderer.render(stack, batcher, controller.getContext(), HotbarRenderer.resolveFilm(controller.getContext()));
            }
        }

        if (!fb.isCustomSize())
        {
            BBSRendering.renderingWorld = false;

            return;
        }

        UIBaseMenu currentMenu = UIScreen.getCurrentMenu();

        if (currentMenu instanceof UIDashboard dashboard && dashboard.getPanels().panel instanceof UIFilmPanel panel)
        {
            try (RenderPassState state = new RenderPassState())
            {
                Framebuffer.bindMinecraft(mc.getFramebuffer());
                effectsRenderer.renderEffects(new MatrixStack(), currentMenu.context.batcher, panel.getRunner().getContext());
                ScreenOverlayRenderer.render(new MatrixStack(), currentMenu.context.batcher, panel.getRunner().getContext(), panel.getData());
            }
        }

        BBSRendering.renderingWorld = false;
    }

    /** The subtitles, the pictures and the HUD of the film that is being seen. */
    private static void renderScreenOverlays()
    {
        MatrixStack matrices = new MatrixStack();

        if (BBSModClient.getCameraController().getCurrent() instanceof PlayCameraController controller)
        {
            ScreenOverlayRenderer.render(matrices, new Batcher2D(null), controller.getContext(), HotbarRenderer.resolveFilm(controller.getContext()));
        }
        else if (UIScreen.getCurrentMenu() instanceof UIDashboard dashboard && dashboard.getPanels().panel instanceof UIFilmPanel panel)
        {
            ScreenOverlayRenderer.render(matrices, dashboard.context.batcher, panel.getRunner().getContext(), panel.getData());
        }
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
        try (RenderPassState state = new RenderPassState())
        {
            Framebuffer.bindMinecraft(MinecraftClient.getInstance().getFramebuffer());
            ModelGlowRenderer.get().finishWorld();
            ModelOutlineRenderer.get().finishWorld();
        }
    }

    static void onRenderChunkLayer(Matrix4f positionMatrix, UIEffectsRenderer effectsRenderer)
    {
        WorldRenderContextImpl worldRenderContext = new WorldRenderContextImpl();
        MinecraftClient mc = MinecraftClient.getInstance();

        worldRenderContext.prepare(
            mc.gameRenderer, mc.worldRenderer, null, null, null, mc.getBufferBuilders().getEntityVertexConsumers()
        );
        worldRenderContext.setMatrixStack(new MatrixStack());

        if (BBSRendering.isIrisShadersEnabled())
        {
            renderCoolStuff(worldRenderContext, effectsRenderer);
        }
    }

    static void renderHud(DrawContext drawContext, float tickDelta)
    {
        Batcher2D batcher2D = new Batcher2D(drawContext);
        VideoRecorder videoRecorder = BBSModClient.getVideoRecorder();

        BBSModClient.getFilms().renderHud(batcher2D, tickDelta);
        CoopSessionClient.pollPopupKeys();
        CoopSessionClient.update();

        if (UIScreen.getCurrentMenu() == null && CoopSessionClient.pendingInvite != null)
        {
            CoopSessionClient.renderPopup(batcher2D, drawContext.getScaledWindowWidth(), drawContext.getScaledWindowHeight());
        }

        if (BBSSettings.recordingOverlays.get() && UIScreen.getCurrentMenu() == null)
        {
            int screenW = drawContext.getScaledWindowWidth();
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
                    BBSModClient.getKeyRecordVideo().getBoundKeyLocalizedText().getString()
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

        try (WorldRenderScope state = new WorldRenderScope())
        {
            renderCoolStuffBody(worldRenderContext, effectsRenderer);
        }
    }

    static void prepareVanillaEntityLighting()
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (client == null || client.gameRenderer == null)
        {
            return;
        }

        setupMatchingWorldDiffuseLighting();
        ShaderDrawScope.setColor(1F, 1F, 1F, 1F);
    }

    static void restoreWorldRenderState()
    {
        GlStateManager._depthMask(true);
        GlStateManager._colorMask(true, true, true, true);
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        ShaderDrawScope.setColor(1F, 1F, 1F, 1F);
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(GL11.GL_LEQUAL);
        GL11.glPolygonOffset(0F, 0F);
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
        CustomVertexConsumerProvider.clearRunnables();
    }

    static void setupWorldLevelDiffuseLighting()
    {
        FormLighting.get().world();
    }

    static void setupMatchingWorldDiffuseLighting()
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (client != null && client.world != null && client.world.getDimension().cardinalLightType() == DimensionType.CardinalLightType.NETHER)
        {
            client.gameRenderer.getDiffuseLighting().setShaderLights(DiffuseLighting.Type.LEVEL);

            return;
        }

        setupWorldLevelDiffuseLighting();
    }

    static int resolveEntityBlockLight(IEntity entity, int fallback)
    {
        if (entity == null || entity.getWorld() == null)
        {
            return fallback;
        }

        BlockPos pos = BlockPos.ofFloored(entity.getX(), entity.getY(), entity.getZ());

        return WorldRenderer.getLightmapCoordinates(entity.getWorld(), pos);
    }

    static int resolveModelBlockLight(ModelBlockEntity entity)
    {
        if (entity == null || entity.getWorld() == null)
        {
            return LightmapTextureManager.MAX_LIGHT_COORDINATE;
        }

        /* Without local lighting the light is the one of the block, however far the form is moved */
        if (!entity.getProperties().isLocalLighting())
        {
            return WorldRenderer.getLightmapCoordinates(entity.getWorld(), entity.getPos());
        }

        Transform transform = entity.getProperties().getTransform();
        BlockPos pos = entity.getPos().add((int) transform.translate.x, (int) transform.translate.y, (int) transform.translate.z);

        return WorldRenderer.getLightmapCoordinates(entity.getWorld(), pos);
    }

    private static void renderCoolStuffBody(WorldRenderContext worldRenderContext, UIEffectsRenderer effectsRenderer)
    {
        if (worldRenderContext.matrices() == null && worldRenderContext instanceof WorldRenderContextImpl impl)
        {
            /* Match the identity stack used for vanilla entities so buffered geometry and VAOs apply view only once. */
            impl.setMatrixStack(new MatrixStack());
        }

        InverseView.set(new Matrix3f().rotation(MinecraftClient.getInstance().gameRenderer.getCamera().getRotation()));
        /* The shadow pass of a shader pack looks from elsewhere */
        InverseView.setView(BBSRendering.getModelViewMatrix());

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

        PovHandDepth depth = PovHandDepth.of(MinecraftClient.getInstance().gameRenderer);
        boolean captureDepth = depth.isActive() && !BBSRendering.isIrisShadowPass() && !BBSRendering.isRenderingOffscreen();

        if (captureDepth)
        {
            if (worldRenderContext.consumers() instanceof VertexConsumerProvider.Immediate immediate)
            {
                immediate.draw();
            }

            depth.captureWorld();
        }

        /* The editor, the playing films and the recording each draw their forms: the water masks of the boats wait for all of them */
        BoatMaskQueue.begin();

        try
        {
            if (MinecraftClient.getInstance().currentScreen instanceof UIScreen screen)
            {
                screen.renderInWorld(worldRenderContext);
            }

            BBSModClient.getFilms().render(worldRenderContext);
        }
        finally
        {
            BoatMaskQueue.flush();

            /* Under Iris, onRenderChunkLayer bakes camera rotation into MatrixStack while
             * RenderSystem's ModelView is identity; flush queued replay shadows/layers before
             * returning to WorldRenderer so they are not double-rotated later. */
            boolean flushIrisEntities = BBSRendering.isIrisShadersEnabled() && !BBSRendering.isIrisShadowPass();

            if ((captureDepth || flushIrisEntities)
                && worldRenderContext.consumers() instanceof VertexConsumerProvider.Immediate immediate)
            {
                immediate.draw();
            }

            if (captureDepth)
            {
                depth.captureReplays();
            }
        }
    }
}
