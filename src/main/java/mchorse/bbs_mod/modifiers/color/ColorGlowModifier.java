package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/** Glow: a fullbright redraw with a halo; a negative intensity darkens. Data only. */
public class ColorGlowModifier extends Modifier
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
    public Link getType()
    {
        return ColorGlowModifierType.ID;
    }
}
