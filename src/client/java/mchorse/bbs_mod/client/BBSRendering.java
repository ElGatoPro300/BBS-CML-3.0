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
import mchorse.bbs_mod.client.world.WorldControlHelper;
import mchorse.bbs_mod.collab.coop.CoopSessionClient;
import mchorse.bbs_mod.effects.color.render.ModelGlowRenderer;
import mchorse.bbs_mod.film.pov.depth.PovHandDepth;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.renderers.fluid.FluidDrawQueue;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.graphics.FormLighting;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.graphics.ProjectionCache;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.WorldRenderScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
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

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.impl.client.rendering.world.WorldRenderContextImpl;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.WindowFramebuffer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.Window;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.dimension.DimensionType;

import net.irisshaders.iris.uniforms.custom.cached.CachedUniform;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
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
    private static Framebuffer framebuffer;
    private static Framebuffer clientFramebuffer;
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
            if (entity.getWorld().isClient())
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

    public static Framebuffer getFramebuffer()
    {
        return framebuffer;
    }

    public static void setupFramebuffer()
    {
        Window window = MinecraftClient.getInstance().getWindow();

        framebuffer = new WindowFramebuffer(window.getFramebufferWidth(), window.getFramebufferHeight());
    }

    public static void resizeExtraFramebuffers()
    {
        Set<Framebuffer> buffers = new HashSet<>();
        MinecraftClient mc = MinecraftClient.getInstance();

        buffers.add(mc.worldRenderer.getEntityOutlinesFramebuffer());
        buffers.add(mc.worldRenderer.getTranslucentFramebuffer());
        buffers.add(mc.worldRenderer.getEntityFramebuffer());
        buffers.add(mc.worldRenderer.getParticlesFramebuffer());
        buffers.add(mc.worldRenderer.getWeatherFramebuffer());
        buffers.add(mc.worldRenderer.getCloudsFramebuffer());

        for (Framebuffer buffer : buffers)
        {
            resizeFramebuffer(buffer);
        }
    }

    public static void resizeFramebuffer(Framebuffer framebuffer)
    {
        if (framebuffer == null)
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        int w = mc.getWindow().getFramebufferWidth();
        int h = mc.getWindow().getFramebufferHeight();

        if (framebuffer.textureWidth == w && framebuffer.textureHeight == h)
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

        MinecraftClient mc = MinecraftClient.getInstance();
        Window window = mc.getWindow();

        BBSRendering.toggleFramebuffer = toggleFramebuffer;

        if (toggleFramebuffer)
        {
            int w = mc.getWindow().getFramebufferWidth();
            int h = mc.getWindow().getFramebufferHeight();

            resizeExtraFramebuffers();

            if (framebuffer.textureWidth != w || framebuffer.textureHeight != h)
            {
                framebuffer.resize(w, h);
            }

            clientFramebuffer = mc.getFramebuffer();

            reassignFramebuffer(framebuffer);

            /* Switching targets is not a window resize. resizeExtraFramebuffers already
             * updates attachments whose dimensions changed, without rebuilding them every frame. */
        }
        else
        {
            reassignFramebuffer(clientFramebuffer);

            if (width != 0)
            {
                /* When a world preview panel is open, the UI draws the preview texture in its block; do not
                 * blit our framebuffer to the full window or the preview would stretch to full screen. */
                UIBaseMenu currentMenu = UIScreen.getCurrentMenu();
                boolean previewPanelShowing = currentMenu instanceof UIModelBlockEditorMenu
                    || currentMenu instanceof UIDashboard dashboard
                    && (dashboard.getPanels().panel instanceof UIFilmPanel
                        || dashboard.getPanels().panel instanceof UIMorphingPanel);
                if (!previewPanelShowing)
                {
                    framebuffer.blitToScreen();
                }
            }

            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(0);
        }
    }

    private static void reassignFramebuffer(Framebuffer framebuffer)
    {
        MinecraftClient.getInstance().framebuffer = framebuffer;
    }

    /* Rendering */

    public static void onWorldRenderBegin()
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        BBSModClient.getFilms().startRenderFrame(mc.getRenderTickCounter().getTickProgress(false));

        UIBaseMenu menu = UIScreen.getCurrentMenu();

        if (menu != null)
        {
            menu.startRenderFrame(mc.getRenderTickCounter().getTickProgress(false));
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
        MinecraftClient mc = MinecraftClient.getInstance();

        /* Safety net: soft draws still queued at the end of the frame are drawn now. */
        BBSModClient.getSoftTransparency().getScheduler().onWorldRenderEnd();

        if (BBSModClient.getCameraController().getCurrent() instanceof PlayCameraController controller)
        {
            MatrixStack stack = new MatrixStack();
            Batcher2D batcher = new Batcher2D(null);

            try (RenderPassState state = new RenderPassState())
            {
                mchorse.bbs_mod.graphics.Framebuffer.bindMinecraft(mc.getFramebuffer());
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
                    mchorse.bbs_mod.graphics.Framebuffer.bindMinecraft(mc.getFramebuffer());
                    effectsRenderer.renderEffects(new MatrixStack(), currentMenu.context.batcher, panel.getRunner().getContext());
                    ScreenOverlayRenderer.render(new MatrixStack(), currentMenu.context.batcher, panel.getRunner().getContext(), panel.getData());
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
            mchorse.bbs_mod.graphics.Framebuffer.bindMinecraft(MinecraftClient.getInstance().getFramebuffer());
            ModelGlowRenderer.get().finishWorld();
            ModelOutlineRenderer.get().finishWorld();
        }
    }

    public static void onRenderBeforeScreen()
    {
        try (RenderPassState state = new RenderPassState())
        {
            Framebuffer source = toggleFramebuffer ? framebuffer : MinecraftClient.getInstance().getFramebuffer();
            Texture texture = getTexture();
            VideoRecorder recorder = BBSModClient.getVideoRecorder();
            boolean resize = texture.width != source.textureWidth || texture.height != source.textureHeight;
            /* Only BBS menus, custom size rendering and video recording read the frame texture. */
            boolean copy = customSize || UIScreen.getCurrentMenu() != null || recorder.isRecording();

            if (resize || copy)
            {
                mchorse.bbs_mod.graphics.Framebuffer.bindMinecraft(source);
                GlStateManager._activeTexture(GL13.GL_TEXTURE0);
                texture.bind();
                if (resize)
                {
                    texture.setSize(source.textureWidth, source.textureHeight);
                }
                if (copy)
                {
                    GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, source.textureWidth, source.textureHeight);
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
            MinecraftClient.getInstance().execute(action);
        }
    }

    public static void scheduleAfterNextExportFrame(Runnable action)
    {
        pendingExportResolutionAction = action;
    }

    public static void onRenderChunkLayer(Matrix4f positionMatrix)
    {
        WorldRenderContextImpl worldRenderContext = new WorldRenderContextImpl();
        MinecraftClient mc = MinecraftClient.getInstance();

        worldRenderContext.prepare(
            mc.gameRenderer, mc.worldRenderer, null, null, null, mc.getBufferBuilders().getEntityVertexConsumers()
        );

        if (isIrisShadersEnabled())
        {
            renderCoolStuff(worldRenderContext);
        }
    }

    public static void renderHud(DrawContext drawContext, float tickDelta)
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
                    BBSModClient.getKeyRecordVideo().getBoundKeyLocalizedText().getString()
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
        GlStateManager._colorMask(true, true, true, true);
        GlStateManager._depthMask(true);
        GlStateManager._enableBlend();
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

    public static void renderCoolStuff(WorldRenderContext worldRenderContext)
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

    private static void renderCoolStuffBody(WorldRenderContext worldRenderContext)
    {
        if (worldRenderContext.matrices() == null && worldRenderContext instanceof WorldRenderContextImpl impl)
        {
            /* Minecraft 1.21.4 and Iris shadow passes already install the view in
             * RenderSystem's model-view stack. Match the identity stack used for
             * vanilla entities so buffered geometry and VAOs apply it only once. */
            impl.setMatrixStack(new MatrixStack());
        }

        InverseView.set(new Matrix3f().rotation(MinecraftClient.getInstance().gameRenderer.getCamera().getRotation()));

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

        PovHandDepth depth = PovHandDepth.of(MinecraftClient.getInstance().gameRenderer);
        boolean captureDepth = depth.isActive() && !isIrisShadowPass() && !isRenderingOffscreen();
        if (captureDepth)
        {
            if (worldRenderContext.consumers() instanceof VertexConsumerProvider.Immediate immediate) immediate.draw();
            depth.captureWorld();
        }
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
            if (captureDepth)
            {
                if (worldRenderContext.consumers() instanceof VertexConsumerProvider.Immediate immediate) immediate.draw();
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
     * Same diffuse choice {@link WorldRenderer} uses before entities:
     * The native level uniform in darkened dimensions, otherwise the shared
     * {@link #setupWorldLevelDiffuseLighting()} basis.
     * Keeps model-block F7 world draws and editor UI previews on one lighting basis.
     */
    public static void setupMatchingWorldDiffuseLighting()
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (client != null && client.world != null && client.world.getDimension().cardinalLightType() == DimensionType.CardinalLightType.NETHER)
        {
            MinecraftClient.getInstance().gameRenderer.getDiffuseLighting().setShaderLights(DiffuseLighting.Type.LEVEL);

            return;
        }

        setupWorldLevelDiffuseLighting();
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

        BlockPos pos = BlockPos.ofFloored(entity.getX(), entity.getY(), entity.getZ());

        return WorldRenderer.getLightmapCoordinates(entity.getWorld(), pos);
    }

    /** World and editor previews sample the same position, including the model-block offset. */
    public static int resolveModelBlockLight(ModelBlockEntity entity)
    {
        if (entity == null || entity.getWorld() == null)
        {
            return LightmapTextureManager.MAX_LIGHT_COORDINATE;
        }

        Transform transform = entity.getProperties().getTransform();
        BlockPos pos = entity.getPos().add((int) transform.translate.x, (int) transform.translate.y, (int) transform.translate.z);

        return WorldRenderer.getLightmapCoordinates(entity.getWorld(), pos);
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
        if (MinecraftClient.getInstance().isOnThread()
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
        if (!MinecraftClient.getInstance().isOnThread())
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
        if (!MinecraftClient.getInstance().isOnThread())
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
        if (!MinecraftClient.getInstance().isOnThread())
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
        if (MinecraftClient.getInstance().isOnThread()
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
        if (!MinecraftClient.getInstance().isOnThread())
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
        if (matrix != null)
        {
            /* Each nested viewport needs its own immutable slice until the frame completes. */
            GpuBufferSlice slice = RenderSystem.getDynamicUniforms().write(matrix,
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
        return RenderSystem.getModelViewMatrix();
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


    public static ShaderProgram getEntityTranslucentProgram()
    {
        if (isIrisShadersEnabled() && isRenderingWorld() && !isRenderingOffscreen())
        {
            ShaderProgram shader = IrisUtils.getEntityProgram();
            if (shader != null)
            {
                return shader;
            }
        }
        return BBSShaders.getModel();
    }

    public static ShaderProgram getImmediateProgram(RenderPipeline pipeline)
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
                ShaderProgram shader = IrisUtils.getProgram(pipeline);
                if (shader != null)
                {
                    return shader;
                }
            }
            if (path.equals("pipeline/trail"))
            {
                ShaderProgram shader = IrisUtils.getTexturedProgram();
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
        MinecraftClient.getInstance().gameRenderer.getDiffuseLighting().setShaderLights(DiffuseLighting.Type.LEVEL);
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
}
