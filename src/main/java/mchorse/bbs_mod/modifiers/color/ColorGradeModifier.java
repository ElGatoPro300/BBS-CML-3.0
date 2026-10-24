package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/** Brightness, contrast, hue (degrees, whole turns kept) and saturation of the texture, before lighting. Data only. */
public class ColorGradeModifier extends Modifier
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
    public Link getType()
    {
        return ColorGradeModifierType.ID;
    }
}
