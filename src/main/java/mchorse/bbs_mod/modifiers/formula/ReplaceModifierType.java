package mchorse.bbs_mod.modifiers.formula;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.resources.Link;

public class ReplaceModifierType extends FormulaModifierType
{
    public static final Link ID = Link.bbs("replace");

    @Override
    public Link getId()
    {
        return ID;
    }

    @Override
    public Modifier create()
    {
        return new ReplaceModifier();
    }
}
