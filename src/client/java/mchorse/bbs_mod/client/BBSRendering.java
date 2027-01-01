package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.events.ModelBlockEntityUpdateCallback;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineFlatField;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineRecordedHulls;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.graphics.FormLighting;
import mchorse.bbs_mod.graphics.PipelineVariants;
import mchorse.bbs_mod.graphics.ProjectionCache;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.modifiers.pbr.PbrValues;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.film.effects.UIEffectsRenderer;
import mchorse.bbs_mod.ui.film.views.MatteWorld;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.iris.IrisUtils;
import mchorse.bbs_mod.utils.iris.ShaderCurves;
import mchorse.bbs_mod.utils.shaders.ShaderMenu;
import mchorse.bbs_mod.utils.sodium.SodiumUtils;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.world.level.block.entity.BlockEntity;

import net.irisshaders.iris.uniforms.custom.cached.CachedUniform;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL33;

import java.io.File;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

public class BBSRendering
{
    private static final UIEffectsRenderer effectsRenderer = new UIEffectsRenderer();
    private static final BBSRenderingFramebuffer framebufferController = new BBSRenderingFramebuffer();

    /**
     * Cached rendered model blocks
     */
    public static final Set<ModelBlockEntity> capturedModelBlocks = new HashSet<>();

    public static boolean canRender;
    public static boolean renderingWorld;

    public static int lastAction;

    public static final Matrix4f camera = new Matrix4f();

    private static boolean iris;
    private static boolean sodium;
    private static boolean optifine;
    private static int framebufferContentUnlitDepth;
    private static int externalShadowPassDepth;

    public static void deleteEffects()
    {
        OutlineFlatField.release();
        OutlineRecordedHulls.release();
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
        return framebufferController.getVideoWidth();
    }

    public static int getVideoHeight()
    {
        return framebufferController.getVideoHeight();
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
        return framebufferController.canReplaceFramebuffer();
    }

    public static boolean hasPendingExportAction()
    {
        return framebufferController.hasPendingExportAction();
    }

    public static boolean isCustomSize()
    {
        return framebufferController.isCustomSize();
    }

    /** @return how many pixels of a target of this size fit in the length of one pixel of the axis the film preview does not squeeze, on x and on y */
    public static float[] getPreviewStretch(int targetWidth, int targetHeight)
    {
        return framebufferController.previewStretch(targetWidth, targetHeight);
    }

    public static void setCustomSize(boolean customSize)
    {
        setCustomSize(customSize, 0, 0);
    }

    public static void setCustomSize(boolean customSize, int w, int h)
    {
        framebufferController.setCustomSize(customSize, w, h);
    }

    public static Texture getTexture()
    {
        return framebufferController.getTexture();
    }

    public static void startTick()
    {
        /* The client ticks while the game is paused but the world does not, so the model blocks would not be captured again: they are kept as they were (the shadows of their forms are drawn from this set) */
        if (Minecraft.getInstance().isPaused())
        {
            return;
        }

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

    public static boolean isSodiumLoaded()
    {
        return sodium;
    }

    /* Framebuffers */

    public static RenderTarget getFramebuffer()
    {
        return framebufferController.getFramebuffer();
    }

    public static void setupFramebuffer()
    {
        framebufferController.setupFramebuffer();
    }

    public static void resizeExtraFramebuffers()
    {
        framebufferController.resizeExtraFramebuffers();
    }

    public static void resizeFramebuffer(RenderTarget framebuffer)
    {
        framebufferController.resizeFramebuffer(framebuffer);
    }

    public static void toggleFramebuffer(boolean toggleFramebuffer)
    {
        framebufferController.toggleFramebuffer(toggleFramebuffer);
    }

    /* Rendering */

    public static void onWorldRenderBegin()
    {
        BBSRenderingWorldPass.onWorldRenderBegin(framebufferController);
    }

    public static void startFilmFrame()
    {
        BBSRenderingWorldPass.startFilmFrame();
    }

    public static void onWorldRenderEnd()
    {
        BBSRenderingWorldPass.onWorldRenderEnd(framebufferController, effectsRenderer);
    }

    public static void onBeforeEntities()
    {
        effectsRenderer.captureTerrainDepth(BBSRenderingWorldPass.resolveActiveEffectsContext());
    }

    public static void onWorldGeometryComplete()
    {
        BBSRenderingWorldPass.onWorldGeometryComplete(effectsRenderer);
    }

    /** Puts the colors that the film gives to the picture on what is being drawn to, and nothing that depends on its edges. */
    public static void renderColorEffects()
    {
        effectsRenderer.renderColors(BBSRenderingWorldPass.resolveActiveEffectsContext());
    }

    public static UIEffectsRenderer getEffectsRenderer()
    {
        return effectsRenderer;
    }

    /** The clips of the film that is being seen, or {@code null}. */
    public static ClipContext getActiveEffectsContext()
    {
        return BBSRenderingWorldPass.resolveActiveEffectsContext();
    }

    public static void onRenderBeforeScreen()
    {
        framebufferController.onRenderBeforeScreen();
    }

    public static void scheduleAfterNextExportFrame(Runnable action)
    {
        framebufferController.scheduleAfterNextExportFrame(action);
    }

    public static void onRenderChunkLayer(Matrix4f positionMatrix)
    {
        BBSRenderingWorldPass.onRenderChunkLayer(positionMatrix, effectsRenderer);
    }

    public static void renderHud(GuiGraphicsExtractor drawContext, float tickDelta)
    {
        BBSRenderingWorldPass.renderHud(drawContext, tickDelta);
    }

    public static void renderRecordingTimerOverlay(Batcher2D batcher2D, String label)
    {
        BBSRenderingWorldPass.renderRecordingTimerOverlay(batcher2D, label, 5, 5);
    }

    public static void restoreGuiRenderState()
    {
        GlStateManager._colorMask(15);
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
        BBSRenderingWorldPass.renderRecordingTimerOverlay(batcher2D, label, x, y);
    }

    public static void renderRecordingTimerOverlayCentered(Batcher2D batcher2D, String label, int screenWidth, int y, boolean countdown)
    {
        BBSRenderingWorldPass.renderRecordingTimerOverlayCentered(batcher2D, label, screenWidth, y, countdown);
    }

    public static void renderCoolStuff(LevelRenderContext worldRenderContext)
    {
        BBSRenderingWorldPass.renderCoolStuff(worldRenderContext, effectsRenderer);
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

    public static boolean isFramebufferContentUnlit()
    {
        return framebufferContentUnlitDepth > 0;
    }

    public static void runFramebufferContentUnlit(Runnable render)
    {
        framebufferContentUnlitDepth += 1;

        try
        {
            render.run();
        }
        finally
        {
            framebufferContentUnlitDepth -= 1;
        }
    }

    public static void restoreWorldRenderState()
    {
        BBSRenderingWorldPass.restoreWorldRenderState();
    }

    public static boolean isIrisShadersEnabled()
    {
        return iris && IrisUtils.isShaderPackEnabled();
    }

    public static boolean isIrisShadowPass()
    {
        return iris && IrisUtils.isShadowPass();
    }

    /**
     * An addon that bakes its own shadow maps draws forms outside the Iris shadow pass. It brackets that work
     * with begin / end so the forms that must not animate or draw there (particle emitters) can tell.
     * Calls nest; always end in a finally block.
     */
    public static void beginExternalShadowPass()
    {
        externalShadowPassDepth += 1;
    }

    public static void endExternalShadowPass()
    {
        externalShadowPassDepth = Math.max(0, externalShadowPassDepth - 1);
    }

    public static boolean isExternalShadowPass()
    {
        return externalShadowPassDepth > 0;
    }

    public static boolean shouldSkipFormInShadowPass(boolean shaderShadowEnabled)
    {
        return !shaderShadowEnabled && isIrisShadowPass();
    }

    public static void setupWorldLevelDiffuseLighting()
    {
        BBSRenderingWorldPass.setupWorldLevelDiffuseLighting();
    }

    public static void setupMatchingWorldDiffuseLighting()
    {
        BBSRenderingWorldPass.setupMatchingWorldDiffuseLighting();
    }

    public static int resolveEntityBlockLight(IEntity entity, int fallback)
    {
        return BBSRenderingWorldPass.resolveEntityBlockLight(entity, fallback);
    }

    public static int resolveModelBlockLight(ModelBlockEntity entity)
    {
        return BBSRenderingWorldPass.resolveModelBlockLight(entity);
    }

    public static boolean useIrisWorldEntityShader(boolean vaoRendered)
    {
        return isRenderingWorld() && (isIrisShadersEnabled() || !vaoRendered);
    }

    public static void trackTexture(Texture texture)
    {
        if (iris)
        {
            IrisUtils.trackTexture(texture);
        }
    }

    public static void trackPbrVariant(Texture variant, Link albedo, PbrValues values)
    {
        if (iris)
        {
            IrisUtils.trackPbrVariant(variant, albedo, values);
        }
    }

    public static void untrackTexture(Texture texture)
    {
        if (iris)
        {
            IrisUtils.untrackTexture(texture);
        }
    }

    public static void clearTrackedTextures()
    {
        if (iris)
        {
            IrisUtils.clearTrackedTextures();
        }
    }

    public static float[] calculateTangents(float[] t, float[] v, float[] n, float[] u)
    {
        return iris ? IrisUtils.calculateTangents(t, v, n, u) : t;
    }

    public static float[] calculateTangents(float[] v, float[] n, float[] u)
    {
        return iris ? IrisUtils.calculateTangents(v, n, u) : v;
    }

    public static void addUniforms(List<CachedUniform> list, Map<String, ShaderCurves.ShaderVariable> variableMap)
    {
        if (iris)
        {
            IrisUtils.addUniforms(list, variableMap);
        }
    }

    public static List<String> getShadersSliderOptions()
    {
        return iris ? IrisUtils.getSliderProperties() : Collections.emptyList();
    }

    public static Map<String, String> getShadersLanguageMap(String language)
    {
        return iris ? IrisUtils.getShadersLanguageMap(language) : Collections.emptyMap();
    }

    public static Map<String, String> getShadersRawLanguageMap(String language)
    {
        return iris ? IrisUtils.getShadersRawLanguageMap(language) : Collections.emptyMap();
    }

    public static ShaderMenu buildShaderMenu()
    {
        return iris ? IrisUtils.buildShaderMenu() : null;
    }

    /* Curves */

    public static float getSunPathRotationDegrees()
    {
        return BBSRenderingCurves.getSunPathRotationDegrees();
    }

    public static Long getTimeOfDay()
    {
        return BBSRenderingCurves.getTimeOfDay();
    }

    public static Double getBrightness()
    {
        return BBSRenderingCurves.getBrightness();
    }

    public static Double getWeather()
    {
        return BBSRenderingCurves.getWeather();
    }

    /** A number of one of the {@link SkyCurves}, or {@code null} when nothing changes it. */
    public static Double getSkyNumber(String id)
    {
        return BBSRenderingCurves.getSkyNumber(id);
    }

    public static Integer getSkyColor(String id)
    {
        return BBSRenderingCurves.getSkyColor(id);
    }

    public static Link getSkyLink(String id)
    {
        return BBSRenderingCurves.getSkyLink(id);
    }

    public static boolean isChromaSkyEnabled()
    {
        return BBSRenderingCurves.isChromaSkyEnabled();
    }

    public static boolean isChromaSkyTerrain()
    {
        return BBSRenderingCurves.isChromaSkyTerrain();
    }

    /**
     * Whether a block entity is skipped while chroma sky hides the terrain. Model blocks can opt in,
     * and the global chroma sky setting overrides their own toggle.
     */
    public static boolean shouldHideChromaBlockEntity(BlockEntity blockEntity)
    {
        MatteWorld world = MatteWorld.current();

        if (world != null)
        {
            return blockEntity instanceof ModelBlockEntity block ? world.hides(block) : !world.terrain();
        }

        if (!isChromaSkyEnabled() || isChromaSkyTerrain())
        {
            return false;
        }

        return !(blockEntity instanceof ModelBlockEntity modelBlock) || !shouldRenderModelBlockOnChroma(modelBlock);
    }

    public static boolean shouldRenderModelBlockOnChroma(ModelBlockEntity modelBlock)
    {
        return BBSSettings.chromaSkyModelBlocks.get() || modelBlock.getProperties().isChromaSky();
    }

    public static boolean isChromaSkyClouds()
    {
        return BBSRenderingCurves.isChromaSkyClouds();
    }

    public static float getChromaSkyBillboard()
    {
        return BBSRenderingCurves.getChromaSkyBillboard();
    }

    public static Integer getChromaSkyColorArgb()
    {
        return BBSRenderingCurves.getChromaSkyColorArgb();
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
        if (isIrisShadersEnabled() && isRenderingWorld() && !isRenderingIsolatedContent())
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
        if (isIrisWorldShadersEnabled() && !isRenderingIsolatedContent())
        {
            String path = pipeline.getLocation().getPath();

            if (pipeline == BBSShaders.modelPipeline || pipeline == RenderPipelines.ENTITY_TRANSLUCENT || pipeline == RenderPipelines.ENTITY_TRANSLUCENT_CULL || path.equals("pipeline/particle_shaders") || path.equals("pipeline/framebuffer"))
            {
                return getEntityTranslucentProgram();
            }

            if (pipeline == RenderPipelines.ENTITY_CUTOUT)
            {
                GlProgram shader = IrisUtils.getProgram(pipeline);

                return shader != null ? shader : getEntityTranslucentProgram();
            }

            if (path.startsWith("pipeline/draw_position_color") || pipeline == RenderPipelines.GLINT)
            {
                GlProgram shader = IrisUtils.getProgram(pipeline);

                if (shader != null)
                {
                    return shader;
                }
            }

            if (path.equals("pipeline/trail"))
            {
                GlProgram shader = IrisUtils.getProgram(pipeline);

                if (shader != null)
                {
                    return shader;
                }
            }
            if (!BBSMod.MOD_ID.equals(pipeline.getLocation().getNamespace()) || PipelineVariants.followsShaderPack(pipeline))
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

    public static void bindSampler(int unit, int sampler)
    {
        if (iris)
        {
            IrisUtils.bindSampler(unit, sampler);
        }
        else
        {
            GL33.glBindSampler(unit, sampler);
        }
    }

    public static void syncIrisAlbedo(int glId)
    {
        if (iris)
        {
            IrisUtils.syncAlbedo(glId);
        }
    }

    public static void renderOffscreen(Runnable render)
    {
        boolean world = renderingWorld;

        /* What is drawn into an offscreen buffer is not a world draw: the world-only paths (the deferred queues, the pack program of the world, the world view of the colour effects) stay off, or a draw is replayed after the buffer is closed, in the main framebuffer with the matrices of the buffer */
        try
        {
            renderingWorld = false;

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
        finally
        {
            renderingWorld = world;
        }
    }

    public static boolean isRenderingOffscreen()
    {
        /* The pictures of a transparent video are the ones of the camera, with all that is put over the world at its end */
        boolean secondary = SecondarySceneRenderer.get().isRendering() && BBSModClient.getVideoRecorder().getMatte().getBackdrop() == null;

        return secondary || isRenderingIsolatedContent();
    }

    /** A form capture bypasses world shaders; a secondary world view retains its own Iris pipeline. */
    public static boolean isRenderingIsolatedContent()
    {
        return FormRenderCommands.get().isOffscreen() || iris && IrisUtils.isRenderingOffscreen();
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
    public static void colorMask(boolean red, boolean green, boolean blue, boolean alpha)
    {
        int mask = (red ? 1 : 0) | (green ? 2 : 0) | (blue ? 4 : 0) | (alpha ? 8 : 0);
        GlStateManager._colorMask(mask);
    }
}
