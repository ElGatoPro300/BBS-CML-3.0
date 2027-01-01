package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.color.mask.ColorMaskLayer;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerReach;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * What the colour modifiers that reach a form contribute in one frame, before it is a plan: the effects and the masks,
 * each with the instance id of its modifier. A mask applies to the effects whose instance id is in its target list.
 * Reusable per frame, no Minecraft. Pure Java.
 */
public final class ColorTable
{
    private record Effect(String instanceId, ColorPassPlan.Kind kind, float a, float b, float c, float d, float e, ColorPassPlan.TintMode mode, List<String> limbs, float flatMix, RenderLayerReach reach)
    {}

    private record Mask(ColorMaskLayer layer, Set<String> targets, RenderLayerReach reach)
    {}

    private final List<Effect> effects = new ArrayList<>();
    private final List<Mask> masks = new ArrayList<>();

    public void addGrade(String instanceId, float brightness, float contrast, float hue, float saturation, List<String> limbs)
    {
        this.addGrade(instanceId, brightness, contrast, hue, saturation, limbs, RenderLayerReach.DEFAULT);
    }

    /** @param reach the render layers the modifier is included in and excludes (the same for every add method) */
    public void addGrade(String instanceId, float brightness, float contrast, float hue, float saturation, List<String> limbs, RenderLayerReach reach)
    {
        this.effects.add(new Effect(instanceId, ColorPassPlan.Kind.GRADE, brightness, contrast, hue, saturation, 0F, ColorPassPlan.TintMode.MULTIPLY, limbs, 0F, reach));
    }

    /** The opacity of the form or of some limbs; {@code replace} sets it instead of multiplying what is there. */
    public void addAlpha(String instanceId, float alpha, boolean replace, List<String> limbs)
    {
        this.addAlpha(instanceId, alpha, replace, limbs, RenderLayerReach.DEFAULT);
    }

    public void addAlpha(String instanceId, float alpha, boolean replace, List<String> limbs, RenderLayerReach reach)
    {
        this.addAlpha(instanceId, alpha, replace, 1F, limbs, reach);
    }

    /** @param strength how much of it is applied, 0 to 1: at 0 the opacity stays as it was */
    public void addAlpha(String instanceId, float alpha, boolean replace, float strength, List<String> limbs, RenderLayerReach reach)
    {
        this.effects.add(new Effect(instanceId, ColorPassPlan.Kind.ALPHA, replace ? alpha : 1F + (alpha - 1F) * strength, 1F - strength, 0F, 0F, 0F, replace ? ColorPassPlan.TintMode.REPLACE : ColorPassPlan.TintMode.MULTIPLY, limbs, 0F, reach));
    }

    /** A paint that is blended into the texture before lighting. */
    public void addPaint(String instanceId, float red, float green, float blue, float intensity, List<String> limbs)
    {
        this.addPaint(instanceId, red, green, blue, intensity, limbs, RenderLayerReach.DEFAULT);
    }

    public void addPaint(String instanceId, float red, float green, float blue, float intensity, List<String> limbs, RenderLayerReach reach)
    {
        this.effects.add(new Effect(instanceId, ColorPassPlan.Kind.PAINT, red, green, blue, intensity, 0F, ColorPassPlan.TintMode.MULTIPLY, limbs, 0F, reach));
    }

    /** A paint that ignores lighting: a flat, luminous colour drawn over the form. */
    public void addLuminousPaint(String instanceId, float red, float green, float blue, float intensity, List<String> limbs)
    {
        this.addLuminousPaint(instanceId, red, green, blue, intensity, limbs, RenderLayerReach.DEFAULT);
    }

    public void addLuminousPaint(String instanceId, float red, float green, float blue, float intensity, List<String> limbs, RenderLayerReach reach)
    {
        this.effects.add(new Effect(instanceId, ColorPassPlan.Kind.LUMINOUS, red, green, blue, intensity, 0F, ColorPassPlan.TintMode.MULTIPLY, limbs, 0F, reach));
    }

    public void addGlow(String instanceId, float red, float green, float blue, float intensity, float radius, List<String> limbs)
    {
        this.addGlow(instanceId, red, green, blue, intensity, radius, 0F, limbs);
    }

    /** A glow with the mix of its color: 0 multiplies the colors of the form, 1 draws the color flat. */
    public void addGlow(String instanceId, float red, float green, float blue, float intensity, float radius, float flatMix, List<String> limbs)
    {
        this.addGlow(instanceId, red, green, blue, intensity, radius, flatMix, false, limbs, RenderLayerReach.DEFAULT);
    }

    /** @param haloOnly whether the halo is drawn instead of the form */
    public void addGlow(String instanceId, float red, float green, float blue, float intensity, float radius, float flatMix, boolean haloOnly, List<String> limbs, RenderLayerReach reach)
    {
        this.effects.add(new Effect(instanceId, ColorPassPlan.Kind.GLOW, red, green, blue, intensity, radius, haloOnly ? ColorPassPlan.TintMode.REPLACE : ColorPassPlan.TintMode.MULTIPLY, limbs, flatMix, reach));
    }

    public void addTint(String instanceId, float red, float green, float blue, float strength, ColorPassPlan.TintMode mode, List<String> limbs)
    {
        this.addTint(instanceId, red, green, blue, strength, mode, limbs, RenderLayerReach.DEFAULT);
    }

    public void addTint(String instanceId, float red, float green, float blue, float strength, ColorPassPlan.TintMode mode, List<String> limbs, RenderLayerReach reach)
    {
        this.effects.add(new Effect(instanceId, ColorPassPlan.Kind.TINT, red, green, blue, strength, 0F, mode, limbs, 0F, reach));
    }

    public void addMask(ColorMaskLayer layer, Set<String> targets)
    {
        this.addMask(layer, targets, RenderLayerReach.DEFAULT);
    }

    /** @param reach where the mask restricts its effects: on an element it does not reach, the effect is drawn in full */
    public void addMask(ColorMaskLayer layer, Set<String> targets, RenderLayerReach reach)
    {
        this.masks.add(new Mask(layer, Set.copyOf(targets), reach));
    }

    public boolean isEmpty()
    {
        return this.effects.isEmpty();
    }

    /**
     * The plan: the tints, paints and grades in stack order, whatever their kind, as each one changes the colour the ones before it left;
     * then the glows, the luminous paints and the alphas, which are not run by the shader, each kind in stack order. Effects that change
     * nothing are left out, and so are the effects of the shader beyond its limit (the last ones of the stack) and the masks beyond theirs
     * (the redraws of glows and luminous paints have no limit).
     */
    public ColorPassPlan plan()
    {
        return this.plan(ColorLimits.DEFAULT);
    }

    /** @param limits the sizes the shader was compiled with */
    public ColorPassPlan plan(ColorLimits limits)
    {
        List<ColorPassPlan.Step> steps = new ArrayList<>();
        int shader = 0;

        for (Effect effect : this.effects)
        {
            if (effect.kind().inShader() && shader < limits.shaderEffects() && !isNeutral(effect))
            {
                steps.add(this.stepOf(effect, limits));
                shader++;
            }
        }

        for (ColorPassPlan.Kind kind : ColorPassPlan.Kind.values())
        {
            if (kind.inShader())
            {
                continue;
            }

            for (Effect effect : this.effects)
            {
                if (effect.kind() == kind && !isNeutral(effect))
                {
                    steps.add(this.stepOf(effect, limits));
                }
            }
        }

        return steps.isEmpty() ? ColorPassPlan.EMPTY : new ColorPassPlan(steps);
    }

    /** An effect with the masks that point at it. */
    private ColorPassPlan.Step stepOf(Effect effect, ColorLimits limits)
    {
        List<Mask> masks = effect.kind() == ColorPassPlan.Kind.ALPHA ? List.of() : this.masksOf(effect, limits.masksPerEffect());
        List<ColorMaskLayer> layers = new ArrayList<>();
        List<RenderLayerReach> reaches = new ArrayList<>();

        for (Mask mask : masks)
        {
            layers.add(mask.layer());
            reaches.add(mask.reach());
        }

        return new ColorPassPlan.Step(effect.kind(), effect.a(), effect.b(), effect.c(), effect.d(), effect.e(), effect.mode(), layers, effect.limbs(), effect.flatMix(), effect.reach(), reaches);
    }

    private List<Mask> masksOf(Effect effect, int limit)
    {
        List<Mask> found = new ArrayList<>();

        for (Mask mask : this.masks)
        {
            if (mask.targets().contains(effect.instanceId()) && found.size() < limit)
            {
                found.add(mask);
            }
        }

        return found;
    }

    private static boolean isNeutral(Effect effect)
    {
        if (effect.kind() == ColorPassPlan.Kind.GRADE)
        {
            return effect.a() == 0F && effect.b() == 1F && effect.c() % 360F == 0F && effect.d() == 1F;
        }

        if (effect.kind() == ColorPassPlan.Kind.ALPHA)
        {
            return effect.mode() == ColorPassPlan.TintMode.MULTIPLY ? effect.a() == 1F : effect.b() == 1F;
        }

        if (effect.kind() != ColorPassPlan.Kind.TINT)
        {
            /* A glow that is only its halo hides the form also when it does not shine */
            return effect.d() == 0F && !(effect.kind() == ColorPassPlan.Kind.GLOW && effect.mode() == ColorPassPlan.TintMode.REPLACE);
        }

        return effect.d() == 0F || (effect.mode() == ColorPassPlan.TintMode.MULTIPLY && effect.a() == 1F && effect.b() == 1F && effect.c() == 1F)
            || (effect.mode() == ColorPassPlan.TintMode.ADD && effect.a() == 0F && effect.b() == 0F && effect.c() == 0F);
    }
}
