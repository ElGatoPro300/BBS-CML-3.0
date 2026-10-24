package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.color.mask.ColorMaskComposer;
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
    private record Effect(String instanceId, ColorPassPlan.Kind kind, float a, float b, float c, float d, ColorPassPlan.TintMode mode)
    {}

    private record Mask(ColorMaskLayer layer, Set<String> targets)
    {}

    private final List<Effect> effects = new ArrayList<>();
    private final List<Mask> masks = new ArrayList<>();

    public void addGrade(String instanceId, float brightness, float contrast, float hue, float saturation)
    {
        this.effects.add(new Effect(instanceId, ColorPassPlan.Kind.GRADE, brightness, contrast, hue, saturation, ColorPassPlan.TintMode.MULTIPLY));
    }

    public void addTint(String instanceId, float red, float green, float blue, float strength, ColorPassPlan.TintMode mode)
    {
        this.effects.add(new Effect(instanceId, ColorPassPlan.Kind.TINT, red, green, blue, strength, mode));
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
     * The plan: tints first, then grades (the order of the master plan), each in the order it was contributed;
     * effects that change nothing are left out, and so are the effects and masks beyond the limits.
     */
    public ColorPassPlan plan()
    {
        List<ColorPassPlan.Step> steps = new ArrayList<>();

        for (ColorPassPlan.Kind kind : ColorPassPlan.Kind.values())
        {
            for (Effect effect : this.effects)
            {
                if (effect.kind() != kind || isNeutral(effect) || steps.size() >= ColorPassPlan.MAX_STEPS)
                {
                    continue;
                }

                steps.add(new ColorPassPlan.Step(kind, effect.a(), effect.b(), effect.c(), effect.d(), effect.mode(), this.masksOf(effect)));
            }
        }

        return steps.isEmpty() ? ColorPassPlan.EMPTY : new ColorPassPlan(steps);
    }

    private List<ColorMaskLayer> masksOf(Effect effect)
    {
        List<ColorMaskLayer> layers = new ArrayList<>();

        for (Mask mask : this.masks)
        {
            if (mask.targets().contains(effect.instanceId()) && layers.size() < ColorMaskComposer.MAX_MASKS)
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

        return effect.d() == 0F || (effect.mode() == ColorPassPlan.TintMode.MULTIPLY && effect.a() == 1F && effect.b() == 1F && effect.c() == 1F)
            || (effect.mode() == ColorPassPlan.TintMode.ADD && effect.a() == 0F && effect.b() == 0F && effect.c() == 0F);
    }
}
