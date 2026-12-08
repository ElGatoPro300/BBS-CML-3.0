package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.effects.ColorTarget;
import mchorse.bbs_mod.modifiers.effects.IColorModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.runtime.LimbReach;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/** A colour that multiplies, adds to or replaces the colour of the surface. RGB only. Data only. */
public class ColorTintModifier extends ColorModifier implements IColorModifier
{
    public final ValueFloat colorR = new ValueFloat("color_r", 1F, 0F, 1F);
    public final ValueFloat colorG = new ValueFloat("color_g", 1F, 0F, 1F);
    public final ValueFloat colorB = new ValueFloat("color_b", 1F, 0F, 1F);
    public final ValueFloat strength = new ValueFloat("strength", 1F, 0F, 1F);
    public final ValueString mode = new ValueString("mode", "multiply");

    public ColorTintModifier()
    {
        this.add(this.colorR);
        this.add(this.colorG);
        this.add(this.colorB);
        this.add(this.strength);
        this.add(this.mode);
    }

    @Override
    public void contributeColor(ColorTarget target, ModifierEnv env)
    {
        LimbReach reach = this.reach(target, env);

        if (reach.isNone())
        {
            return;
        }

        target.table().addTint(
            this.instanceId.get(),
            this.keyedFloat(env, "color_r", this.colorR.get()),
            this.keyedFloat(env, "color_g", this.colorG.get()),
            this.keyedFloat(env, "color_b", this.colorB.get()),
            this.keyedFloat(env, "strength", this.strength.get()),
            ColorPassPlan.TintMode.fromId(this.mode.get()),
            limbsOf(reach),
            this.renderLayers.reach()
        );
    }

    @Override
    public Link getType()
    {
        return ColorTintModifierType.ID;
    }

    @Override
    public ColorPassPlan.Kind shaderKind()
    {
        return ColorPassPlan.Kind.TINT;
    }

    @Override
    public boolean isNeutral()
    {
        float r = this.colorR.get();
        float g = this.colorG.get();
        float b = this.colorB.get();

        return this.strength.get() == 0F
            || ColorPassPlan.TintMode.MULTIPLY.id.equals(this.mode.get()) && r == 1F && g == 1F && b == 1F
            || ColorPassPlan.TintMode.ADD.id.equals(this.mode.get()) && r == 0F && g == 0F && b == 0F;
    }
}
