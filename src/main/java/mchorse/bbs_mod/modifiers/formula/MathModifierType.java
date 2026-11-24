package mchorse.bbs_mod.modifiers.formula;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.resources.Link;

public class MathModifierType extends FormulaModifierType
{
    public static final Link ID = Link.bbs("math");

    @Override
    public Link getId()
    {
        return ID;
    }

    @Override
    public Modifier create()
    {
        return new MathModifier();
    }
}
