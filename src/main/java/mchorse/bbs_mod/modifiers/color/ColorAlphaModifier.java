package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/** Opacity of the whole form or of the chosen limbs; it is never masked. Data only. */
public class ColorAlphaModifier extends ColorModifier
{
    public final ValueFloat alpha = new ValueFloat("alpha", 1F, 0F, 1F);
    public final ValueString mode = new ValueString("mode", "multiply");

    public ColorAlphaModifier()
    {
        this.add(this.alpha);
        this.add(this.mode);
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
