package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/** Paint: blends the surface toward a colour; a negative intensity darkens. Data only. */
public class ColorPaintModifier extends Modifier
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
    public Link getType()
    {
        return ColorPaintModifierType.ID;
    }
}
