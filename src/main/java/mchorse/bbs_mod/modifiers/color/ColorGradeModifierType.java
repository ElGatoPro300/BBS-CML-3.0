package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.resources.Link;

/** Type of {@link ColorGradeModifier}. */
public class ColorGradeModifierType extends ColorModifierType
{
    public static final Link ID = Link.bbs("color_grade");

    public ColorGradeModifierType()
    {
        super(ID, ColorVariables.GRADE);
    }

    @Override
    public Modifier create()
    {
        return new ColorGradeModifier();
    }
}
