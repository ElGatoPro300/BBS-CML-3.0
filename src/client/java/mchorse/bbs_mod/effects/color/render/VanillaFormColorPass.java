package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.BBSSettings;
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

    private static boolean nativePrograms;

    /** @return whether the form is drawn into the world with a shader pack, whose programs take the effects instead of the ones of BBS */
    public static boolean usesPack()
    {
        return BBSRendering.isIrisShadersEnabled() && BBSRendering.isRenderingWorld() && !nativePrograms;
    }

    /**
     * Runs a draw whose effects use the programs of BBS even in the world with a shader pack: a form that is drawn after the pack composed
     * the frame has nothing of the pack to follow.
     */
    public static void forcingNativePrograms(Runnable draw)
    {
        boolean previous = nativePrograms;

        nativePrograms = true;

        try
        {
            draw.run();
        }
        finally
        {
            nativePrograms = previous;
        }
    }

    /** A block: one block wide and deep and one high, standing on the origin of the form. */
    public static final ColorBounds BLOCK = ColorBounds.UNIT;

    /** An item model: a cube of one block centred on the origin of the form. */
    public static final ColorBounds ITEM = new ColorBounds(-0.5D, -0.5D, -0.5D, 0.5D, 0.5D, 0.5D);

    /** A thin slab around a flat quad, so a FORM mask of the quad has a depth to measure against. */
    private static final double SLAB = 0.01D;

    /** The unit cube of a flat form that has no measure of its own (an extruded image), centred on its origin. */
    public static final ColorBounds CUBE = ITEM;

    private VanillaFormColorPass()
    {}

    /** @param quadXY the corners of a quad as x, y pairs, in the space of the stack the form is drawn with */
    public static ColorBounds quadBounds(float[] quadXY)
    {
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;

        for (int i = 0; i + 1 < quadXY.length; i += 2)
        {
            minX = Math.min(minX, quadXY[i]);
            maxX = Math.max(maxX, quadXY[i]);
            minY = Math.min(minY, quadXY[i + 1]);
            maxY = Math.max(maxY, quadXY[i + 1]);
        }

        return new ColorBounds(minX, minY, -SLAB, maxX, maxY, SLAB);
    }

    /** @return the colour plan of the body of the form this frame (the effects that reach the render layer 0), with the opacity steps still in it */
    public static ColorPassPlan planOf(Form form)
    {
        return ColorElementPlans.bodyOf(ColorModifierPlans.planOf(form));
    }

    /** @return the colour plan of the form this frame, whatever render layers each effect reaches: for the draws that tell the elements apart (the shells of the outline) */
    public static ColorPassPlan wholePlanOf(Form form)
    {
        return ColorModifierPlans.planOf(form);
    }

    /**
     * @return the effects of a form that vanilla draws through a vertex consumer (a block, an item, a structure): the ones of the whole form that can show. With a shader pack too: the layers
     *         of the pack take them (see {@code PackColorPasses}); {@link #effectsOf} is for the forms that do not
     */
    public static ColorPassPlan layerEffectsOf(ColorPassPlan plan, ColorBounds bounds)
    {
        return plan.isEmpty() ? ColorPassPlan.EMPTY : plan.forLimb(null).visibleIn(bounds);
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
     * The effects of a flat form that draws its glows with the program of the pack, as the model form does: without a pack the same plan as
     * {@link #effectsOf}; with one, only the glows (the effects that run in the shader and the luminous paints are left out: the first need a
     * program that carries them, the second go after the frame, see {@link #luminousAfterPack}).
     */
    public static ColorPassPlan glowEffectsOf(ColorPassPlan plan, ColorBounds bounds)
    {
        if (plan.isEmpty() || !(BBSRendering.isIrisShadersEnabled() && BBSRendering.isRenderingWorld()))
        {
            return effectsOf(plan, bounds);
        }

        return plan.forLimb(null).visibleIn(bounds).glowOnly();
    }

    /**
     * The luminous paints of the whole form, to draw after the pack composed the frame, or none: the paint is flat color over the form, which the
     * program of the pack would light again. Only in the world with a pack, and when the setting that lets a form draw after the pack is on.
     */
    public static ColorPassPlan luminousAfterPack(ColorPassPlan plan, ColorBounds bounds)
    {
        if (plan.isEmpty() || !usesPack() || !canDrawAfterPack())
        {
            return ColorPassPlan.EMPTY;
        }

        return plan.forLimb(null).visibleIn(bounds).luminousOnly();
    }

    /** @return whether a form may draw after the pack composed the frame (the setting {@code postCompositeDepth}) */
    public static boolean canDrawAfterPack()
    {
        return BBSSettings.postCompositeDepth == null || BBSSettings.postCompositeDepth.get();
    }

    /**
     * The effects of a mob: the plan with the effects that name bones still in it, for {@link MobColorLimbs} to draw bone by bone (with a shader
     * pack the mob draws them with the programs of the pack).
     */
    public static ColorPassPlan limbEffectsOf(ColorPassPlan plan)
    {
        return plan;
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

    /**
     * Draws a form with its effects when a pack draws the world: the glows go through the program of the pack (a patched one takes them), so the program
     * is given; without a pack it is the same as the other overload.
     *
     * @param packProgram the program the form is drawn with under a pack
     */
    public static void run(ColorPassPlan plan, ColorBounds bounds, MatrixStack root, Color color, int light, Supplier<ShaderProgram> packProgram, ModelSurfaceColorPass.Draw draw)
    {
        if (plan.isEmpty() || !usesPack())
        {
            run(plan, bounds, root, color, light, draw);

            return;
        }

        ModelSurfaceColorPass.render(plan, bounds, false, root, packProgram, color, light, draw);
    }

    /** @return the shader to set for a draw, or {@code null} when vanilla keeps its own */
    public static ShaderProgram shaderOf(Supplier<ShaderProgram> program)
    {
        return program == PLAIN ? null : program.get();
    }
}
