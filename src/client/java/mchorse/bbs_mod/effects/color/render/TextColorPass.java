package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;

import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The colour modifiers on the text of a Label form: the executor of the text layers of vanilla. Their glyph quads carry
 * no normal or overlay, so the effects that run in the draw (tint, paint, grade, with their masks) use the text variant
 * of the model shader. The redraws (glow, luminous paint) are not drawn for text.
 */
public final class TextColorPass
{
    /** A thin slab around the flat text, so a FORM mask has a depth to measure against. */
    private static final double SLAB = 0.01D;

    private TextColorPass()
    {}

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
    public static void run(ColorPassPlan formPlan, ColorBounds bounds, MatrixStack root, Consumer<Supplier<ShaderProgram>> draw)
    {
        ColorPassPlan plan = VanillaFormColorPass.effectsOf(formPlan, bounds);

        if (plan.isEmpty())
        {
            draw.accept(VanillaFormColorPass.PLAIN);

            return;
        }

        MaskedModelColorPass.renderText(plan.shaderSteps(), bounds, root, draw);
    }
}
