package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.effects.color.render.ColorShaders;
import mchorse.bbs_mod.effects.color.render.ModelGlowRenderer;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.forms.renderers.mob.MobPackColorPass;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.BlendFactor;

import java.util.function.Consumer;

/**
 * The colour effects of a form that vanilla draws through a vertex consumer (a block, an item, a structure) with a shader pack. It is the route of the mob form
 * ({@code MobFormRenderer#renderPackPass}) for any form of that kind, with nothing of its own: the layers keep the programs of the pack, which are patched to take the colour layers,
 * and {@link MobPackColorPass} puts the effects into each one as the layer starts to draw. The order is the one of the passes without a pack: the effects of the shader (tint, paint,
 * grade, with their masks), the glows (the halo captured with the programs of BBS and the redraw in the program of the pack), and the luminous paints, drawn in the program of the pack with its emission
 * boost (see {@link MobPackColorPass#emitting}). Without a pack, or with nothing to draw, it is the pass the forms always had.
 * Render thread only.
 */
public final class PackColorPasses
{
    /** One draw of the form with the layers it has: {@code hook} is called when each layer starts to draw, with its program set (it is {@code null} when no pass has anything to put). */
    @FunctionalInterface
    public interface PackDraw
    {
        void render(Color shade, int illumination, Consumer<RenderType> hook);
    }

    /** One draw of the form with a program of BBS in every layer ({@code null}: the layers of vanilla keep their own). */
    @FunctionalInterface
    public interface ShadedDraw
    {
        void render(RenderPipeline effect, Color shade, int illumination);
    }

    private PackColorPasses()
    {}

    /**
     * Draws a form with its effects.
     *
     * @param root the stack of the form where the bounds are measured, before the form moves its own origin
     */
    public static void run(ColorPassPlan plan, ColorBounds bounds, PoseStack root, Color base, int light, PackDraw pack, ShadedDraw shaded)
    {
        if (plan.isEmpty() || !MobPackColorPass.isActive())
        {
            VanillaFormColorPass.run(plan, bounds, root, base, light, (program, color, illumination) -> shaded.render(VanillaFormColorPass.shaderOf(program), color, illumination));

            return;
        }

        if (!plan.isHaloOnly())
        {
            try (MobPackColorPass pass = MobPackColorPass.shaderSteps(plan.shaderSteps(), bounds, root))
            {
                pack.render(base, light, pass::layer);
            }
        }

        for (ColorPassPlan.Step step : plan.passes(ColorPassPlan.Kind.GLOW))
        {
            SurfaceColor glow = new SurfaceColor(step.a(), step.b(), step.c(), step.d(), SpatialColorMask.DISABLED, step.e(), step.flatMix());

            if (glow.intensity() == 0F)
            {
                continue;
            }

            ColorPassPlan layers = ColorPassPlan.of(step);

            /* The halo is drawn apart, with the program of BBS, as without a pack */
            ModelGlowRenderer.get().capture(glow, layers, bounds, root, ColorShaders.ENTITY, base,
                (selected, shade, illumination) -> shaded.render(VanillaFormColorPass.shaderOf(selected), shade, illumination));

            if (layers.isHaloOnly())
            {
                continue;
            }

            Color emission = base.copy();
            /* Half-float HDR targets cannot represent brighter finite colors. */
            float magnitude = Math.min(65504F, Math.max(1F, Math.abs(glow.intensity())));

            emission.r *= magnitude;
            emission.g *= magnitude;
            emission.b *= magnitude;

            float gain = MobPackColorPass.gainOf(emission);

            redraw(MobPackColorPass.redraw(glow, 2, layers, bounds, root, glow.intensity() > 0F ? BlendFactor.SRC_ALPHA : BlendFactor.ZERO, glow.intensity() > 0F ? BlendFactor.ONE : BlendFactor.ONE_MINUS_SRC_ALPHA, gain),
                MobPackColorPass.unitOf(emission, gain), pack);
        }

        /* The luminous paints are drawn in the pass of the pack, with its emission boost so that it does not shade them again (it adds light, it does not make them flat: the faces keep a little of their diffuse light) */
        for (ColorPassPlan.Step step : plan.passes(ColorPassPlan.Kind.LUMINOUS))
        {
            SurfaceColor paint = new SurfaceColor(step.a(), step.b(), step.c(), step.d(), SpatialColorMask.DISABLED);

            redraw(MobPackColorPass.redraw(paint, 3, ColorPassPlan.of(step), bounds, root, BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA, 1F).emitting(1F), new Color().set(1F, 1F, 1F, base.a), pack);
        }
    }

    /** A redraw over the form: the glow is added to what is there, the paint covers it, and neither writes depth. */
    private static void redraw(MobPackColorPass pass, Color color, PackDraw pack)
    {
        try (RenderPassState state = new RenderPassState(); pass)
        {
            pack.render(color, LightTexture.FULL_BRIGHT, pass::layer);
        }
    }
}
