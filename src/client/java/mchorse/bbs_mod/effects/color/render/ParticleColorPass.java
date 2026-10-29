package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.ColorStepMath;
import mchorse.bbs_mod.particles.emitter.Particle;
import mchorse.bbs_mod.particles.emitter.ParticleColorAdjust;

import java.util.ArrayList;
import java.util.List;

/**
 * The colour modifiers of a particle form, run on the CPU on the colour of every particle: the tints, paints and grades in the order
 * of the plan, then the alphas. It takes only what a whole particle can show: the effects of the whole form (no limbs) and, for now, the
 * ones no mask restricts. Glows and luminous paints are redraws and are not part of it. One instance per renderer, filled for each draw.
 */
public final class ParticleColorPass implements ParticleColorAdjust
{
    private final List<ColorPassPlan.Step> steps = new ArrayList<>();
    private final float[] rgb = new float[3];

    private ColorPassPlan plan = ColorPassPlan.EMPTY;
    private boolean alpha;

    /**
     * @return whether the plan changes the colour of a particle (the emitter gets no adjust when it does not, so a form with no
     *         colour modifier pays nothing)
     */
    public boolean set(ColorPassPlan plan)
    {
        this.steps.clear();

        ColorPassPlan whole = plan.forLimb(null);

        for (ColorPassPlan.Step step : whole.shaderSteps().steps())
        {
            if (step.masks().isEmpty())
            {
                this.steps.add(step);
            }
        }

        this.plan = plan;
        this.alpha = plan.alphaOfForm(1F) != 1F || plan.alphaOfForm(0.5F) != 0.5F;

        return !this.steps.isEmpty() || this.alpha;
    }

    @Override
    public void apply(Particle particle)
    {
        if (!this.steps.isEmpty())
        {
            this.rgb[0] = particle.r;
            this.rgb[1] = particle.g;
            this.rgb[2] = particle.b;

            for (ColorPassPlan.Step step : this.steps)
            {
                ColorStepMath.apply(step, 1F, this.rgb);
            }

            particle.r = clamp(this.rgb[0]);
            particle.g = clamp(this.rgb[1]);
            particle.b = clamp(this.rgb[2]);
        }

        if (this.alpha)
        {
            particle.a = this.plan.alphaOfForm(particle.a);
        }
    }

    private static float clamp(float value)
    {
        return Math.max(0F, Math.min(1F, value));
    }
}
