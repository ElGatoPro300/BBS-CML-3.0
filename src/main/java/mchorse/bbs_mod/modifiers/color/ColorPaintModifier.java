package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.effects.ColorTarget;
import mchorse.bbs_mod.modifiers.effects.IColorModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.runtime.LimbReach;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/** Paint: blends the surface toward a colour; a negative intensity darkens. Data only. */
public class ColorPaintModifier extends ColorModifier implements IColorModifier
{
    public final ValueFloat colorR = new ValueFloat("color_r", 1F, 0F, 1F);
    public final ValueFloat colorG = new ValueFloat("color_g", 1F, 0F, 1F);
    public final ValueFloat colorB = new ValueFloat("color_b", 1F, 0F, 1F);
    public final ValueFloat intensity = new ValueFloat("intensity", 0F, -1F, 1F);
    public final ValueBoolean luminous = new ValueBoolean("luminous", false);

    public ColorPaintModifier()
    {
        this.add(this.colorR);
        this.add(this.colorG);
        this.add(this.colorB);
        this.add(this.intensity);
        this.add(this.luminous);
    }

    @Override
    public void contributeColor(ColorTarget target, ModifierEnv env)
    {
        LimbReach reach = this.reach(target, env);

        if (reach.isNone())
        {
            return;
        }

        float red = this.keyedFloat(env, "color_r", this.colorR.get());
        float green = this.keyedFloat(env, "color_g", this.colorG.get());
        float blue = this.keyedFloat(env, "color_b", this.colorB.get());
        float intensity = this.keyedFloat(env, "intensity", this.intensity.get());

        /* A luminous paint only brightens; a negative intensity darkens before lighting, whatever the toggle says */
        if (this.keyedFlag(env, "luminous", this.luminous.get()) && intensity > 0F)
        {
            target.table().addLuminousPaint(this.instanceId.get(), red, green, blue, intensity, limbsOf(reach), this.renderLayers.reach());
        }
        else
        {
            target.table().addPaint(this.instanceId.get(), red, green, blue, intensity, limbsOf(reach), this.renderLayers.reach());
        }
    }

    @Override
    public Link getType()
    {
        return ColorPaintModifierType.ID;
    }

    @Override
    public ColorPassPlan.Kind shaderKind()
    {
        return this.luminous.get() ? null : ColorPassPlan.Kind.PAINT;
    }

    @Override
    public boolean isNeutral()
    {
        return this.intensity.get() == 0F;
    }
}
