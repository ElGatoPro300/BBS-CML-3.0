package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.iris.IrisTextProgram;

import net.minecraft.client.renderer.CompiledShaderProgram;

import com.mojang.blaze3d.vertex.PoseStack;

/**
 * The colour modifiers on the text of a Label form: the executor of the text layers of vanilla. Their glyph quads carry
 * no normal or overlay, so every program of the passes (the draw itself, the glow capture and the emission redraws) has
 * a text variant, chosen through {@link ColorShaders#TEXT}.
 */
public final class TextColorPass
{
    /** A thin slab around the flat text, so a FORM mask has a depth to measure against. */
    private static final double SLAB = 0.01D;

    private TextColorPass()
    {}

    /** @return whether the text program of the pack was patched to take the color effects and their masks (so the effects of the text run in it, as the ones of an entity) */
    private static boolean packTakesEffects()
    {
        if (!VanillaFormColorPass.usesPack())
        {
            return false;
        }

        CompiledShaderProgram program = IrisTextProgram.get();

        return program != null && ColorMaskUniformScope.supports(program.getProgramId());
    }

    /**
     * @param scale the size of a text pixel in blocks
     * @return the box of the text in the space the form is placed in (before the pixels are scaled, so in blocks): the
     *         text grows down in pixels, which is up in blocks
     */
    public static ColorBounds bounds(float scale, int x, int y, int w, int h)
    {
        return new ColorBounds(x * scale, -(y + h) * scale, -SLAB, (x + w) * scale, -y * scale, SLAB);
    }

    /**
     * Draws the text with the effects of the plan.
     *
     * @param root the stack of the form where the bounds are measured, before the pixels are scaled
     * @param draw draws the text with the given shader ({@link VanillaFormColorPass#PLAIN} when it keeps the one of vanilla)
     */
    public static void run(ColorPassPlan formPlan, ColorBounds bounds, PoseStack root, Color color, int light, ModelSurfaceColorPass.Draw draw)
    {
        ColorPassPlan plan = packTakesEffects() ? formPlan.forLimb(null).visibleIn(bounds) : VanillaFormColorPass.addedEffectsOf(formPlan, bounds);

        if (plan.isEmpty())
        {
            draw.render(VanillaFormColorPass.PLAIN, color, light);

            return;
        }

        ModelSurfaceColorPass.render(plan, bounds, false, root, VanillaFormColorPass.PLAIN, ColorShaders.TEXT, color, light, draw);
    }
}
