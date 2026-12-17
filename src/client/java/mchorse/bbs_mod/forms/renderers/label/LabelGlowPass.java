package mchorse.bbs_mod.forms.renderers.label;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.render.MultiBufferSource;
import mchorse.bbs_mod.client.renderer.TextHelper;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.ColorModifierPlans;
import mchorse.bbs_mod.effects.color.render.FlatQuadGlow;
import mchorse.bbs_mod.effects.color.render.MaskedModelColorPass;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.PackEmission;
import mchorse.bbs_mod.effects.color.render.TextColorPass;
import mchorse.bbs_mod.effects.color.render.TextPassState;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextGlow;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.iris.IrisTextProgram;

import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.rendertype.RenderType;

import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.backend.opengl.GlProgram;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.util.function.Consumer;

/**
 * Color modifier, emissive glow redraw, and visibility helpers for {@link LabelForm}.
 */
public final class LabelGlowPass
{
    public static final float SCALE = 1F / 16F;
    public static final float UNITS_PER_DEPTH = 400F;

    private static final ThreadLocal<Float> OFFSET_UNITS = ThreadLocal.withInitial(() -> 0F);

    public static void setOffsetUnits(float units)
    {
        OFFSET_UNITS.set(units);
    }

    public static void applyOffset()
    {
        float units = OFFSET_UNITS.get();

        if (units > 0F)
        {
            GlState._polygonOffset(1F, units);
            GlState._enablePolygonOffset();
        }
    }

    public static void drawText(LabelForm form, PoseStack root, int x, int y, int w, int h, Color color, int light, TextDraw draw)
    {
        if (root == null)
        {
            draw.draw(false, color.getARGBColor());

            return;
        }

        ColorBounds bounds = TextColorPass.bounds(SCALE, x, y, w, h);
        ColorPassPlan colorPlan = ColorElementPlans.bodyOf(ColorModifierPlans.planOf(form));
        int base = VanillaFormColorPass.usesPack() ? darkened(color, colorPlan) : color.getARGBColor();

        TextColorPass.run(colorPlan, bounds, root, color, light, (program, tint, illumination) ->
        {
            GlProgram effect = VanillaFormColorPass.shaderOf(program);
            boolean hasEffect = !VanillaFormColorPass.isPlain(program);
            boolean redraw = hasEffect && (ModelSurfaceColorPass.isRedrawing() || FlatQuadGlow.isCapturing());

            if (!redraw)
            {
                if (hasEffect)
                {
                    RenderPipeline effectPipeline = BBSShaders.pipelineOf(effect);

                    try (CustomVertexConsumerProvider.LayerScope layers = FormUtilsClient.getProvider().withLayerState(effectPipeline, null, null, false))
                    {
                        CustomVertexConsumerProvider.hijackVertexFormat((layer) -> FramebufferEmission.onProgram(effect));
                        draw.draw(false, base);
                    }

                    return;
                }

                draw.draw(false, base);

                return;
            }

            if (VanillaFormColorPass.usesPack() && GlState.isOpenGl() && GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB) == GL11.GL_ZERO && !FlatQuadGlow.isCapturing())
            {
                return;
            }

            int alpha = (int) (MathUtils.clamp(tint.a, 0F, 1F) * 255F) << 24;

            redrawGlow(effect, tint, false, (r, g, b) -> draw.draw(true, alpha | channel(r) << 16 | channel(g) << 8 | channel(b)));
        });
    }

    public static void redrawGlow(GlProgram effect, Color tint, boolean once, OutlineTextGlow.Copies draw)
    {
        Runnable state = TextPassState.capture();
        boolean capture = FlatQuadGlow.isCapturing();
        boolean additive = !capture && (!GlState.isOpenGl() || GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB) != GL11.GL_ZERO);

        boolean masked = !capture && ModelSurfaceColorPass.redrawingMasked() && VanillaFormColorPass.usesPack() && MaskedModelColorPass.supportsRedraw(effect);
        GlProgram pack = masked
            ? (PackEmission.supports(effect) ? effect : null)
            : additive ? emissiveText() : null;
        float factor = Math.max(1F, Math.max(tint.r, Math.max(tint.g, tint.b)));
        Consumer<RenderType> previous = CustomVertexConsumerProvider.getHijack();
        RenderPipeline effectPipeline = (pack == null || masked) && effect != null ? BBSShaders.pipelineOf(effect) : null;

        CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
        {
            state.run();
            applyOffset();

            if (once && !capture)
            {
                GlState._depthMask(true);
                GlState._depthFunc(DepthConvention.CLOSER);

                if (additive)
                {
                    GlState._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
                }
            }
        });

        if (pack == null)
        {
            ShaderDrawScope.setColor(tint.r, tint.g, tint.b, 1F);
        }

        try (CustomVertexConsumerProvider.LayerScope layers = FormUtilsClient.getProvider().withLayerState(effectPipeline, null, null, false);
             PackEmission boost = pack == null ? null : new PackEmission(pack, factor * Math.min(1F, Math.abs(ModelSurfaceColorPass.redrawingIntensity()))))
        {
            if (pack == null)
            {
                draw.run(1F, 1F, 1F);
            }
            else
            {
                draw.run(tint.r / factor, tint.g / factor, tint.b / factor);
            }
        }
        finally
        {
            ShaderDrawScope.setColor(1F, 1F, 1F, 1F);
            FramebufferEmission.afterDraw();

            if (previous == null)
            {
                CustomVertexConsumerProvider.clearRunnables();
            }
            else
            {
                CustomVertexConsumerProvider.hijackVertexFormat(previous);
            }
        }
    }

    public static GlProgram emissiveText()
    {
        if (!VanillaFormColorPass.usesPack())
        {
            return null;
        }

        GlProgram program = IrisTextProgram.get();

        return PackEmission.supports(program) ? program : null;
    }

    public static void drawVisible(Font renderer, String text, float x, float y, int argb, boolean shadow, Matrix4f matrix, MultiBufferSource provider, Font.DisplayMode type, int background, int light)
    {
        if ((argb >>> 24) < 4)
        {
            return;
        }

        TextHelper.drawInBatch(renderer, text, x, y, argb, shadow, matrix, provider, type, background, light);
    }

    public static int channel(float value)
    {
        return (int) (MathUtils.clamp(value, 0F, 1F) * 255F + 0.5F);
    }

    public static boolean isScreen()
    {
        return Math.abs(BBSRendering.getProjectionMatrix().m33() - 1F) < 1.0E-4F;
    }

    private static int darkened(Color color, ColorPassPlan plan)
    {
        float sum = 0F;

        for (ColorPassPlan.Step step : plan.passes(ColorPassPlan.Kind.GLOW))
        {
            if (step.d() < 0F && step.masks().isEmpty() && step.limbs().isEmpty())
            {
                sum -= step.d();
            }
        }

        float dim = Math.max(0F, 1F - sum);

        return new Color().set(color.r * dim, color.g * dim, color.b * dim, color.a).getARGBColor();
    }

    private LabelGlowPass()
    {}

    @FunctionalInterface
    public interface TextDraw
    {
        void draw(boolean redraw, int color);
    }
}
