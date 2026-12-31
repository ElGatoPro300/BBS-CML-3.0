package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.effects.ColorTarget;
import mchorse.bbs_mod.modifiers.effects.IColorModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/** Opacity of the whole form or of the chosen limbs; it is never masked. Data only. */
public class ColorAlphaModifier extends ColorModifier implements IColorModifier
{
    public final ValueFloat alpha = new ValueFloat("alpha", 1F, 0F, 1F);
    public final ValueString mode = new ValueString("mode", "multiply");

    public ColorAlphaModifier()
    {
        this.add(this.alpha);
        this.add(this.mode);
    }

    @Override
    public void contributeColor(ColorTarget target, ModifierEnv env)
    {
        float alpha = this.keyedFloat(env, "alpha", this.alpha.get());
        boolean set = "set".equals(this.mode.get());

        this.eachPart(target, env, (reach, strength) ->
            target.table().addAlpha(this.instanceId.get(), alpha, set, strength, limbsOf(reach), this.renderLayers.reach()));
    }

    @Override
    public boolean canBeMasked()
    {
        return false;
    }

    @Override
    public Link getType()
    {
        return ColorAlphaModifierType.ID;
    }
}
