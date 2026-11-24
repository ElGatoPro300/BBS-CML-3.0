package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.resources.Link;

/** Type of {@link ColorAlphaModifier}. */
public class ColorAlphaModifierType extends ColorModifierType
{
    public static final Link ID = Link.bbs("color_alpha");

    public ColorAlphaModifierType()
    {
        super(ID, ColorVariables.ALPHA);
    }

    @Override
    public Modifier create()
    {
        return new ColorAlphaModifier();
    }
}
