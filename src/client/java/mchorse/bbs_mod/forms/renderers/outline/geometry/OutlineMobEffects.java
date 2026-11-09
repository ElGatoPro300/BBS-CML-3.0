package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.render.ColorLayerUniformScope;
import mchorse.bbs_mod.effects.color.render.ColorMaskUniformScope;
import mchorse.bbs_mod.effects.color.render.ColorWorldView;
import mchorse.bbs_mod.effects.color.render.MobColorLimbs;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

/**
 * The color effects of the form that the shader runs before lighting (tint, paint, grade, each with its masks) over the shells of the outline of a mob. The program of the
 * outline carries the same uniforms as the model program ({@code bbs_color_mask.glsl}): while a scope of this class is open, what is drawn with that program takes the effects,
 * measured in the box of the mob and the stack of the form, as the body of the mob does.
 */
final class OutlineMobEffects
{
    private OutlineMobEffects()
    {}

    /**
     * @return the effects that run in the shader for the cuboids of a bone: the plan of that bone, as the body of the mob draws it ({@link MobColorLimbs})
     */
    static ColorPassPlan stepsOf(ColorPassPlan formPlan, ColorBounds bounds, String bone)
    {
        if (formPlan.isEmpty())
        {
            return ColorPassPlan.EMPTY;
        }

        return MobColorLimbs.planOfBone(formPlan, bounds, bone).shaderSteps();
    }

    /**
     * Puts the effects in the program until the scope is closed.
     *
     * @param root the stack of the form, where the bounds of the masks are measured
     * @return the scope, or {@code null} when there is nothing to put (no effect, or a program that cannot take them)
     */
    static Scope open(ShaderProgram program, ColorPassPlan steps, ColorBounds bounds, MatrixStack root)
    {
        if (program == null || steps.isEmpty() || !ColorMaskUniformScope.supports(program.getGlRef()) || !ColorLayerUniformScope.supports(program.getGlRef()))
        {
            return null;
        }

        Matrix4f rootView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(root.peek().getPositionMatrix());

        return new Scope(new ColorMaskUniformScope(program.getGlRef(), ColorEffects.DEFAULT, rootView, SurfaceColor.DISABLED, 0), new ColorLayerUniformScope(program.getGlRef(), steps, bounds, rootView, ColorWorldView::current));
    }

    /** The two sets of uniforms of an effect, put back together. */
    static final class Scope implements AutoCloseable
    {
        private final ColorMaskUniformScope mask;
        private final ColorLayerUniformScope layers;

        private Scope(ColorMaskUniformScope mask, ColorLayerUniformScope layers)
        {
            this.mask = mask;
            this.layers = layers;
        }

        @Override
        public void close()
        {
            this.layers.close();
            this.mask.close();
        }
    }
}
