package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.resources.Link;

/** Type of {@link ColorGlowModifier}. */
public class ColorGlowModifierType extends ColorModifierType
{
    public static final Link ID = Link.bbs("color_glow");

    public ColorGlowModifierType()
    {
        super(ID, ColorVariables.GLOW);
    }

    @Override
    public Modifier create()
    {
        return new ColorGlowModifier();
    }
}
