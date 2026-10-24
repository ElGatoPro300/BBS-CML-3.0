package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;

import java.util.function.Supplier;

/**
 * The colour modifiers on the forms that are drawn by vanilla through a vertex consumer (Block and Item): the executor
 * of these forms. The plan is the same one the model forms use; the passes draw the layers of vanilla with the BBS model
 * shader, which takes the layer uniforms. With a shader pack the effects are left out, since the layers of vanilla are
 * the ones the pack transforms and the shader of the pack cannot be asked for here.
 */
public final class VanillaFormColorPass
{
    /** What a draw receives when no effect changes the shader: the layers of vanilla keep their own. */
    public static final Supplier<ShaderProgram> PLAIN = () -> null;

    /** A block: one block wide and deep and one high, standing on the origin of the form. */
    public static final ColorBounds BLOCK = ColorBounds.UNIT;

    /** An item model: a cube of one block centred on the origin of the form. */
    public static final ColorBounds ITEM = new ColorBounds(-0.5D, -0.5D, -0.5D, 0.5D, 0.5D, 0.5D);

    private VanillaFormColorPass()
    {}

    /** @return the colour plan of the form this frame, with the opacity steps still in it */
    public static ColorPassPlan planOf(Form form)
    {
        return ColorModifierPlans.planOf(form);
    }

    /** @return the effects to draw of a plan: the ones of the whole form that can show, none with a shader pack */
    public static ColorPassPlan effectsOf(ColorPassPlan plan, ColorBounds bounds)
    {
        if (plan.isEmpty() || (BBSRendering.isIrisShadersEnabled() && BBSRendering.isRenderingWorld()))
        {
            return ColorPassPlan.EMPTY;
        }

        return plan.forLimb(null).visibleIn(bounds);
    }

    /**
     * Draws a form with its effects.
     *
     * @param root the stack of the form where the bounds are measured, before the form moves its own origin
     * @param draw draws the form with the given shader ({@link #PLAIN} when it keeps the one of vanilla)
     */
    public static void run(ColorPassPlan plan, ColorBounds bounds, MatrixStack root, Color color, int light, ModelSurfaceColorPass.Draw draw)
    {
        if (plan.isEmpty())
        {
            draw.render(PLAIN, color, light);

            return;
        }

        ModelSurfaceColorPass.render(plan, bounds, false, root, PLAIN, color, light, draw);
    }

    /** @return the shader to set for a draw, or {@code null} when vanilla keeps its own */
    public static ShaderProgram shaderOf(Supplier<ShaderProgram> program)
    {
        return program == PLAIN ? null : program.get();
    }
}
