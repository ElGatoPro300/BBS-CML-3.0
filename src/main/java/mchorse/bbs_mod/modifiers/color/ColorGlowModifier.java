package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.effects.ColorTarget;
import mchorse.bbs_mod.modifiers.effects.IColorModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.runtime.LimbReach;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/** Glow: a fullbright redraw with a halo; a negative intensity darkens. Data only. */
public class ColorGlowModifier extends ColorModifier implements IColorModifier
{
    public final ValueFloat colorR = new ValueFloat("color_r", 1F, 0F, 1F);
    public final ValueFloat colorG = new ValueFloat("color_g", 1F, 0F, 1F);
    public final ValueFloat colorB = new ValueFloat("color_b", 1F, 0F, 1F);
    public final ValueFloat intensity = new ValueFloat("intensity", 0F, -1F, Float.MAX_VALUE);
    public final ValueFloat radius = new ValueFloat("radius", 0F, 0F, 128F);

    public ColorGlowModifier()
    {
        this.add(this.colorR);
        this.add(this.colorG);
        this.add(this.colorB);
        this.add(this.intensity);
        this.add(this.radius);
    }

    @Override
    public void contributeColor(ColorTarget target, ModifierEnv env)
    {
        LimbReach reach = this.reach(target, env);

        if (reach.isNone())
        {
            return;
        }

        target.table().addGlow(
            this.instanceId.get(),
            this.value(env, "color_r", this.colorR.get()),
            this.value(env, "color_g", this.colorG.get()),
            this.value(env, "color_b", this.colorB.get()),
            this.value(env, "intensity", this.intensity.get()),
            this.value(env, "radius", this.radius.get()),
            limbsOf(reach)
        );
    }

    @Override
    public Link getType()
    {
        return ColorGlowModifierType.ID;
    }
}
