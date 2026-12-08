package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.effects.ColorTarget;
import mchorse.bbs_mod.modifiers.effects.IColorModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.runtime.LimbReach;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/** Brightness, contrast, hue (degrees, whole turns kept) and saturation of the texture, before lighting. Data only. */
public class ColorGradeModifier extends ColorModifier implements IColorModifier
{
    public final ValueFloat brightness = new ValueFloat("brightness", 0F);
    public final ValueFloat contrast = new ValueFloat("contrast", 1F);
    public final ValueFloat hue = new ValueFloat("hue", 0F, -3600F, 3600F);
    public final ValueFloat saturation = new ValueFloat("saturation", 1F);

    public ColorGradeModifier()
    {
        this.add(this.brightness);
        this.add(this.contrast);
        this.add(this.hue);
        this.add(this.saturation);
    }

    @Override
    public void contributeColor(ColorTarget target, ModifierEnv env)
    {
        LimbReach reach = this.reach(target, env);

        if (reach.isNone())
        {
            return;
        }

        float resolvedBrightness = this.keyedFloat(env, "brightness", this.brightness.get());
        float resolvedContrast = this.keyedFloat(env, "contrast", this.contrast.get());
        float resolvedHue = this.keyedFloat(env, "hue", this.hue.get());
        float resolvedSaturation = this.keyedFloat(env, "saturation", this.saturation.get());

        target.table().addGrade(this.instanceId.get(), resolvedBrightness, resolvedContrast, resolvedHue, resolvedSaturation, limbsOf(reach), this.renderLayers.reach());
    }

    @Override
    public Link getType()
    {
        return ColorGradeModifierType.ID;
    }

    @Override
    public ColorPassPlan.Kind shaderKind()
    {
        return ColorPassPlan.Kind.GRADE;
    }

    @Override
    public boolean isNeutral()
    {
        return this.brightness.get() == 0F && this.contrast.get() == 1F && this.hue.get() % 360F == 0F && this.saturation.get() == 1F;
    }
}
