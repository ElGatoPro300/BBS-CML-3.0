package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.hud.HudRenderScope;
import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.film.UISubtitleRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.iris.IrisDepthBridge;

import net.minecraft.client.Minecraft;

import org.joml.Matrix4f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class UIEffectsRenderer
{
    private static final String GRADE_PREFIX = "grade.";

    private final ColorTintPass colorTintPass = new ColorTintPass();
    private final EyeMaskPass eyeMaskPass = new EyeMaskPass();
    private final LetterboxPass letterboxPass = new LetterboxPass();

    private final SceneProjection projection = new SceneProjection();
    private final CinematicDepthShader cinematicDepthShader = new CinematicDepthShader(this.projection);
    private final CameraFocusShader cameraFocusShader = new CameraFocusShader(this.projection);
    private final ScreenBlurShader screenBlurShader = new ScreenBlurShader();
    private final BloomShader bloomShader = new BloomShader();
    private final OpticalDistortionShader opticalDistortionShader = new OpticalDistortionShader();
    private final ColorGradeShader colorGradeShader = new ColorGradeShader();
    private final StylizedShader stylizedShader = new StylizedShader(this.projection);
    private final ImpactFrameShader impactShader = new ImpactFrameShader(this.projection);
    private final DrawnLookShader drawnLookShader = new DrawnLookShader(this.projection);
    private final SwirlShader swirlShader = new SwirlShader();
    private final PixelSortShader pixelSortShader = new PixelSortShader();

    private Texture screenScratchTex;
    private final EffectsDepthCapture sceneDepth = new EffectsDepthCapture();
    private final EffectsDepthCapture terrainDepth = new EffectsDepthCapture();
    private boolean hasSceneDepth;
    private boolean hasTerrainDepth;

    private static void drawOverlay(int width, int height, Consumer<Batcher2D> draw)
    {
        FormRenderCommands.get().getHudGui().render(Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTextureView(), width, height, draw);
    }

    public void delete()
    {
        this.cinematicDepthShader.delete();
        this.cameraFocusShader.delete();
        this.screenBlurShader.delete();
        this.bloomShader.delete();
        this.opticalDistortionShader.delete();
        this.colorGradeShader.delete();
        this.stylizedShader.delete();
        this.impactShader.delete();
        this.drawnLookShader.delete();
        this.swirlShader.delete();
        this.pixelSortShader.delete();

        if (this.screenScratchTex != null)
        {
            this.screenScratchTex.delete();
            this.screenScratchTex = null;
        }
        this.sceneDepth.delete();
        this.terrainDepth.delete();

        this.hasSceneDepth = false;
        this.hasTerrainDepth = false;
    }

    private Texture captureScreen()
    {
        RenderTarget fb = Minecraft.getInstance().gameRenderer.mainRenderTarget();

        this.screenScratchTex = PostProcessShaderHelper.captureFramebuffer(fb, this.screenScratchTex);

        return this.screenScratchTex;
    }

    public void captureTerrainDepth(ClipContext context)
    {
        if (this.isImpactActive(context))
        {
            this.hasTerrainDepth = this.terrainDepth.capture();
        }
    }

    public void captureSceneDepth(ClipContext context)
    {
        if (this.needsSceneDepth(context))
        {
            this.projection.capture();
            this.hasSceneDepth = this.sceneDepth.capture();
        }
    }

    private boolean isImpactActive(ClipContext context)
    {
        if (context == null)
        {
            return false;
        }

        Map<String, Double> values = EffectsClip.getValues(context);

        return values != null && values.getOrDefault(EffectsClip.IMPACT_STRENGTH, 0D) > 0.0001D;
    }

    private boolean needsSceneDepth(ClipContext context)
    {
        if (context == null)
        {
            return false;
        }

        Map<String, Double> values = EffectsClip.getValues(context);

        if (values == null || values.isEmpty())
        {
            return false;
        }

        return values.getOrDefault(EffectsClip.IMPACT_STRENGTH, 0D) > 0.0001D
            || CameraFocus.isActive(values)
            || DrawnLookShader.hasOutline(values)
            || values.getOrDefault(EffectsClip.UNDERWATER_STRENGTH, 0D) > 0.0001D
            || values.getOrDefault(EffectsClip.HALFTONE_STRENGTH, 0D) > 0.0001D;
    }

    private int resolveSceneDepthTexId()
    {
        if (this.hasSceneDepth && this.sceneDepth.texture() != null)
        {
            return this.sceneDepth.texture().id;
        }

        if (BBSRendering.isIrisShadersEnabled())
        {
            /* Iris preserves this depth before the main target is reused for the hand pass. */
            IrisDepthBridge.SceneDepth irisDepth = IrisDepthBridge.sceneDepthBeforeHands();

            if (irisDepth != null)
            {
                return irisDepth.texture();
            }
        }

        return 0;
    }

    /** Only the colors, which are the same on the whole picture. */
    public void renderColors(ClipContext context)
    {
        Map<String, Double> values = context == null ? null : EffectsClip.getValues(context);

        if (values == null || values.isEmpty())
        {
            return;
        }

        Map<String, Double> colors = new HashMap<>(values);

        colors.keySet().removeIf((key) -> !key.startsWith(GRADE_PREFIX));
        this.renderColors(colors, values, EffectsClip.getColorValues(context));
    }

    /** The colors with the vignette, the grain and the rest of what goes with them. */
    public void renderAllColors(ClipContext context)
    {
        Map<String, Double> values = context == null ? null : EffectsClip.getValues(context);

        if (values != null && !values.isEmpty())
        {
            this.renderColors(values, values, EffectsClip.getColorValues(context));
        }
    }

    /** What changes where things are seen, from the depth of what was just drawn: it is the same for the color and for the transparency of a picture. */
    public void renderMovingEffects(ClipContext context)
    {
        Map<String, Double> values = context == null ? null : EffectsClip.getValues(context);

        if (values == null || values.isEmpty())
        {
            return;
        }

        int depth = this.resolveSceneDepthTexId();

        try (HudRenderScope scope = new HudRenderScope())
        {
            this.drawnLookShader.applyOutline(values, EffectsClip.getColorValues(context), depth, this::captureScreen);
            this.cameraFocusShader.apply(values, depth, this::captureScreen);
            this.screenBlurShader.apply(values, this::captureScreen);
            this.opticalDistortionShader.apply(values, this::captureScreen);
            this.swirlShader.apply(values, this::captureScreen);
        }
    }

    /** What changes the light of the picture and covers nothing. */
    public void renderLightEffects(ClipContext context)
    {
        Map<String, Double> values = context == null ? null : EffectsClip.getValues(context);

        if (values == null || values.isEmpty())
        {
            return;
        }

        try (HudRenderScope scope = new HudRenderScope())
        {
            this.drawnLookShader.applyCartoon(values, this::captureScreen);
            this.bloomShader.apply(values, EffectsClip.getColorValues(context), EffectsClip.getTextures(context), this::captureScreen);
        }
    }

    /** What is drawn over the whole picture. */
    public void renderCoveringEffects(ClipContext context)
    {
        Map<String, Double> values = context == null ? null : EffectsClip.getValues(context);

        if (values == null || values.isEmpty())
        {
            return;
        }

        Map<String, Integer> colors = EffectsClip.getColorValues(context);

        try (HudRenderScope scope = new HudRenderScope())
        {
            this.stylizedShader.apply(values, colors, 0, this::captureScreen);

            int width = UISubtitleRenderer.getCanvasWidth();
            int height = UISubtitleRenderer.getCanvasHeight();

            this.setupOverlay(width, height);
            drawOverlay(width, height, (local) ->
            {
                this.eyeMaskPass.render(local, width, height, values, colors);
                this.letterboxPass.render(local, width, height, values, colors);
            });
        }
    }

    /** The depth that was kept is of a picture that is over. */
    public void forgetSceneDepth()
    {
        this.hasSceneDepth = false;
        this.hasTerrainDepth = false;
    }

    private void renderColors(Map<String, Double> colors, Map<String, Double> values, Map<String, Integer> colorValues)
    {
        try (HudRenderScope scope = new HudRenderScope())
        {
            this.colorGradeShader.apply(colors, colorValues, this::captureScreen);

            int width = UISubtitleRenderer.getCanvasWidth();
            int height = UISubtitleRenderer.getCanvasHeight();

            this.setupOverlay(width, height);
            drawOverlay(width, height, (local) -> this.colorTintPass.render(local, width, height, values, colorValues));
        }
    }

    private void setupOverlay(int width, int height)
    {
        float zExtent = Math.max(1000F, Math.max(width, height) * 8F);

        BBSRendering.setProjectionMatrix(DepthConvention.ortho(new Matrix4f(), 0, width, height, 0, -zExtent, zExtent), ProjectionType.ORTHOGRAPHIC);
        GlStateManager._depthFunc(GL11.GL_ALWAYS);
        GlStateManager._disableCull();
        GlStateManager._enableBlend(0);
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    public void renderEffects(PoseStack stack, Batcher2D batcher, ClipContext context)
    {
        if (context == null || batcher == null)
        {
            this.hasSceneDepth = false;
            this.hasTerrainDepth = false;

            return;
        }

        Map<String, Double> values = EffectsClip.getValues(context);
        Map<String, Integer> colorValues = EffectsClip.getColorValues(context);

        boolean hasValues = values != null && !values.isEmpty();
        boolean hasColorValues = colorValues != null && !colorValues.isEmpty();

        if (!hasValues && !hasColorValues)
        {
            this.hasSceneDepth = false;
            this.hasTerrainDepth = false;

            return;
        }

        int sceneDepthId = this.resolveSceneDepthTexId();
        int terrainDepthId = this.hasTerrainDepth && this.terrainDepth.texture() != null ? this.terrainDepth.texture().id : sceneDepthId;

        Supplier<Texture> screenCapture = this::captureScreen;

        batcher.flush();
        try (HudRenderScope scope = new HudRenderScope(stack))
        {
            /* 1. GPU Post-processing shader passes (all sharing one scratch texture) */
            this.drawnLookShader.applyCartoon(values, screenCapture);
            this.drawnLookShader.applyOutline(values, colorValues, sceneDepthId, screenCapture);
            this.cameraFocusShader.apply(values, sceneDepthId, screenCapture);
            this.cinematicDepthShader.apply(values, colorValues, sceneDepthId, screenCapture);
            this.screenBlurShader.apply(values, screenCapture);
            this.bloomShader.apply(values, colorValues, EffectsClip.getTextures(context), screenCapture);
            this.opticalDistortionShader.apply(values, screenCapture);
            this.swirlShader.apply(values, screenCapture);
            this.pixelSortShader.apply(values, screenCapture);
            this.colorGradeShader.apply(values, colorValues, screenCapture);
            this.stylizedShader.apply(values, colorValues, sceneDepthId, screenCapture);
            this.impactShader.apply(values, colorValues, sceneDepthId, terrainDepthId, screenCapture);

            /* 2. 2D geometric and color overlay passes */
            RenderTarget fb = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            int width = UISubtitleRenderer.getCanvasWidth();
            int height = UISubtitleRenderer.getCanvasHeight();

            this.setupOverlay(width, height);

            final int canvasWidth = width;
            final int canvasHeight = height;
            FormRenderCommands.get().getHudGui().render(fb.getColorTextureView(), width, height, local ->
            {
                this.colorTintPass.render(local, canvasWidth, canvasHeight, values, colorValues);
                this.eyeMaskPass.render(local, canvasWidth, canvasHeight, values, colorValues);
                this.letterboxPass.render(local, canvasWidth, canvasHeight, values, colorValues);
            });

        }
        finally
        {
            this.hasSceneDepth = false;
            this.hasTerrainDepth = false;
        }
    }
}
