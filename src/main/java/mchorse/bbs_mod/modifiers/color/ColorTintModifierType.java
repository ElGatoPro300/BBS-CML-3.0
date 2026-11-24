package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.resources.Link;

/** Type of {@link ColorTintModifier}. */
public class ColorTintModifierType extends ColorModifierType
{
    public static final Link ID = Link.bbs("color_tint");

    public ColorTintModifierType()
    {
        super(ID, ColorVariables.TINT);
    }

    @Override
    public Modifier create()
    {
        return new ColorTintModifier();
    }
}
