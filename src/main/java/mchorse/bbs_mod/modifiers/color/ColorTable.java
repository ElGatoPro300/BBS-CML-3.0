package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.color.mask.ColorMaskLayer;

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
    private record Effect(String instanceId, ColorPassPlan.Kind kind, float a, float b, float c, float d, float e, ColorPassPlan.TintMode mode, List<String> limbs, float flatMix)
    {
        private Effect(String instanceId, ColorPassPlan.Kind kind, float a, float b, float c, float d, float e, ColorPassPlan.TintMode mode, List<String> limbs)
        {
            this(instanceId, kind, a, b, c, d, e, mode, limbs, 0F);
        }
    }

    private record Mask(ColorMaskLayer layer, Set<String> targets)
    {}

    private final List<Effect> effects = new ArrayList<>();
    private final List<Mask> masks = new ArrayList<>();

    public void addGrade(String instanceId, float brightness, float contrast, float hue, float saturation, List<String> limbs)
    {
        this.effects.add(new Effect(instanceId, ColorPassPlan.Kind.GRADE, brightness, contrast, hue, saturation, 0F, ColorPassPlan.TintMode.MULTIPLY, limbs));
    }

    /** The opacity of the form or of some limbs; {@code replace} sets it instead of multiplying what is there. */
    public void addAlpha(String instanceId, float alpha, boolean replace, List<String> limbs)
    {
        this.effects.add(new Effect(instanceId, ColorPassPlan.Kind.ALPHA, alpha, 0F, 0F, 0F, 0F, replace ? ColorPassPlan.TintMode.REPLACE : ColorPassPlan.TintMode.MULTIPLY, limbs));
    }

    /** A paint that is blended into the texture before lighting. */
    public void addPaint(String instanceId, float red, float green, float blue, float intensity, List<String> limbs)
    {
        this.effects.add(new Effect(instanceId, ColorPassPlan.Kind.PAINT, red, green, blue, intensity, 0F, ColorPassPlan.TintMode.MULTIPLY, limbs));
    }

    /** A paint that ignores lighting: a flat, luminous colour drawn over the form. */
    public void addLuminousPaint(String instanceId, float red, float green, float blue, float intensity, List<String> limbs)
    {
        this.effects.add(new Effect(instanceId, ColorPassPlan.Kind.LUMINOUS, red, green, blue, intensity, 0F, ColorPassPlan.TintMode.MULTIPLY, limbs));
    }

    public void addGlow(String instanceId, float red, float green, float blue, float intensity, float radius, List<String> limbs)
    {
        this.addGlow(instanceId, red, green, blue, intensity, radius, 0F, limbs);
    }

    /** A glow with the mix of its color: 0 multiplies the colors of the form, 1 draws the color flat. */
    public void addGlow(String instanceId, float red, float green, float blue, float intensity, float radius, float flatMix, List<String> limbs)
    {
        this.effects.add(new Effect(instanceId, ColorPassPlan.Kind.GLOW, red, green, blue, intensity, radius, ColorPassPlan.TintMode.MULTIPLY, limbs, flatMix));
    }

    public void addTint(String instanceId, float red, float green, float blue, float strength, ColorPassPlan.TintMode mode, List<String> limbs)
    {
        this.effects.add(new Effect(instanceId, ColorPassPlan.Kind.TINT, red, green, blue, strength, 0F, mode, limbs));
    }

    public void addMask(ColorMaskLayer layer, Set<String> targets)
    {
        this.masks.add(new Mask(layer, Set.copyOf(targets)));
    }

    public boolean isEmpty()
    {
        return this.effects.isEmpty();
    }

    /**
     * The plan: tints, paints and grades (the order of the master plan), then glows and luminous paints, each in the
     * order it was contributed; effects that change nothing are left out, and so are the effects of the shader beyond its
     * limit and the masks beyond theirs (the redraws of glows and luminous paints have no limit).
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

        for (ColorPassPlan.Kind kind : ColorPassPlan.Kind.values())
        {
            for (Effect effect : this.effects)
            {
                if (effect.kind() != kind || isNeutral(effect) || (kind.inShader() && shader >= limits.shaderEffects()))
                {
                    continue;
                }

                steps.add(new ColorPassPlan.Step(kind, effect.a(), effect.b(), effect.c(), effect.d(), effect.e(), effect.mode(), effect.kind() == ColorPassPlan.Kind.ALPHA ? List.of() : this.masksOf(effect, limits.masksPerEffect()), effect.limbs(), effect.flatMix()));

                if (kind.inShader())
                {
                    shader++;
                }
            }
        }

        return steps.isEmpty() ? ColorPassPlan.EMPTY : new ColorPassPlan(steps);
    }

    private List<ColorMaskLayer> masksOf(Effect effect, int limit)
    {
        List<ColorMaskLayer> layers = new ArrayList<>();

        for (Mask mask : this.masks)
        {
            if (mask.targets().contains(effect.instanceId()) && layers.size() < limit)
            {
                layers.add(mask.layer());
            }
        }

        return layers;
    }

    private static boolean isNeutral(Effect effect)
    {
        if (effect.kind() == ColorPassPlan.Kind.GRADE)
        {
            return effect.a() == 0F && effect.b() == 1F && effect.c() % 360F == 0F && effect.d() == 1F;
        }

        if (effect.kind() == ColorPassPlan.Kind.ALPHA)
        {
            return effect.mode() == ColorPassPlan.TintMode.MULTIPLY && effect.a() == 1F;
        }

        if (effect.kind() != ColorPassPlan.Kind.TINT)
        {
            return effect.d() == 0F;
        }

        return effect.d() == 0F || (effect.mode() == ColorPassPlan.TintMode.MULTIPLY && effect.a() == 1F && effect.b() == 1F && effect.c() == 1F)
            || (effect.mode() == ColorPassPlan.TintMode.ADD && effect.a() == 0F && effect.b() == 0F && effect.c() == 0F);
    }
}
