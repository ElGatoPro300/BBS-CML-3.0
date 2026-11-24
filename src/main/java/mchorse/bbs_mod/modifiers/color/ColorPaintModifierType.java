package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.resources.Link;

/** Type of {@link ColorPaintModifier}. */
public class ColorPaintModifierType extends ColorModifierType
{
    public static final Link ID = Link.bbs("color_paint");

    public ColorPaintModifierType()
    {
        super(ID, ColorVariables.PAINT);
    }

    @Override
    public Modifier create()
    {
        return new ColorPaintModifier();
    }
}
