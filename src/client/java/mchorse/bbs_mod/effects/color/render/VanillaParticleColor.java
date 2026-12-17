package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.ColorStepMath;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskComposer;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskLayer;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskShape;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The colour modifiers that reach the particles of a Particle effects modifier, run on the CPU on the colour of each particle: the
 * tints, paints and grades in the order of the plan, then the alphas. A mask is read once per particle, at its <b>centre</b>, and
 * decides how much of the effect the whole particle takes (no gradient inside the sprite: the vanilla particle program has no
 * masks). Glow, luminous paints and glints do not apply to these particles.
 *
 * <p>What is taken from a plan and the masks at one moment is a {@link Snapshot}: the particle that keeps one (frozen at birth) keeps
 * the parameters and the weight it was born with, and one that does not has a new one every frame. One instance is filled for each
 * draw with {@link #set}.</p>
 */
public final class VanillaParticleColor
{
    /**
     * @param plan    the plan the alphas are read from
     * @param steps   the tints, paints and grades in their order
     * @param weights how much of each step the particle takes, from its masks at that moment
     */
    public record Snapshot(ColorPassPlan plan, List<ColorPassPlan.Step> steps, float[] weights)
    {}

    private final Map<ColorMaskLayer, ColorMaskImage> images = new IdentityHashMap<>();
    private final ColorReplayPoints replays = new ColorReplayPoints();
    private final float[] rgb = new float[3];

    private ColorPassPlan plan = ColorPassPlan.EMPTY;
    private List<ColorPassPlan.Step> steps = List.of();
    private ColorBounds bounds = ColorBounds.UNIT;

    /**
     * @param bounds the box of the form that a mask in the Form space is relative to
     * @return whether the plan changes the colour of a particle: with no colour modifier reaching them the particles keep their own
     */
    public boolean set(ColorPassPlan plan, ColorBounds bounds)
    {
        this.plan = plan;
        this.steps = plan.forLimb(null).shaderSteps().steps();
        this.bounds = bounds == null ? ColorBounds.UNIT : bounds;
        this.replays.clear();
        this.images.clear();

        /* Read now: an image binds a texture the first time it is read, which must not happen in the middle of a draw */
        for (ColorPassPlan.Step step : this.steps)
        {
            for (ColorMaskLayer layer : step.masks())
            {
                if (layer.volume().shape() == ColorMaskShape.TEXTURE && !this.images.containsKey(layer))
                {
                    this.images.put(layer, ColorMaskImage.of(layer.texture()));
                }
            }
        }

        return !this.steps.isEmpty() || this.alters();
    }

    /**
     * Takes the plan as it is, with the weight of each mask at a place.
     *
     * @param local the place in the space of the form (blocks, the origin of the form)
     * @param world the place in the world
     */
    public Snapshot snapshot(double localX, double localY, double localZ, double worldX, double worldY, double worldZ)
    {
        float[] weights = new float[this.steps.size()];

        for (int i = 0; i < weights.length; i++)
        {
            ColorPassPlan.Step step = this.steps.get(i);

            weights[i] = step.masks().isEmpty() ? 1F : ColorMaskComposer.weight(step.masks(), localX, localY, localZ, worldX, worldY, worldZ,
                this.bounds, this.images::get, this.replays::toReplay);
        }

        return new Snapshot(this.plan, this.steps, weights);
    }

    /**
     * The snapshot of another plan that keeps the mask weights an earlier one took: a particle that is frozen keeps its weights, while
     * the plan changes with its age. It fits only when the plan has the same effects in the same order; {@code null} when it does not.
     */
    public Snapshot withWeights(float[] weights)
    {
        return weights.length == this.steps.size() ? new Snapshot(this.plan, this.steps, weights) : null;
    }

    /**
     * Draws the particle with its own colour changed by the snapshot; with none, with the colour it has before any effect.
     *
     * @param tint what the colour of the particle is multiplied by before the effects (red, green, blue, opacity), {@code null} for none
     */
    public static void paint(ManagedVanillaParticle particle, Snapshot snapshot, float[] tint)
    {
        float red = particle.bbs$baseRed() * (tint == null ? 1F : tint[0]);
        float green = particle.bbs$baseGreen() * (tint == null ? 1F : tint[1]);
        float blue = particle.bbs$baseBlue() * (tint == null ? 1F : tint[2]);
        float alpha = particle.bbs$baseAlpha() * (tint == null ? 1F : tint[3]);

        if (snapshot != null)
        {
            float[] rgb = {red, green, blue};

            for (int i = 0; i < snapshot.steps().size(); i++)
            {
                if (snapshot.weights()[i] > 0F)
                {
                    ColorStepMath.apply(snapshot.steps().get(i), snapshot.weights()[i], rgb);
                }
            }

            red = clamp(rgb[0]);
            green = clamp(rgb[1]);
            blue = clamp(rgb[2]);
            alpha = clamp(snapshot.plan().alphaOfForm(alpha));
        }

        particle.bbs$setColor(red, green, blue, alpha);
    }

    private boolean alters()
    {
        return this.plan.alphaOfForm(1F) != 1F || this.plan.alphaOfForm(0.5F) != 0.5F;
    }

    private static float clamp(float value)
    {
        return Math.max(0F, Math.min(1F, value));
    }
}
