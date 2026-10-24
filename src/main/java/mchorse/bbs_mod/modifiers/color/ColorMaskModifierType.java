package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.resources.Link;

import java.util.List;

/** Type of {@link ColorMaskModifier}: a data-only modifier of the Form scope, whose masks other colour modifiers use. */
public class ColorMaskModifierType extends ColorModifierType
{
    public static final Link ID = Link.bbs("color_mask");

    public ColorMaskModifierType()
    {
        super(ID, ColorVariables.MASK);
    }

    @Override
    public Modifier create()
    {
        return new ColorMaskModifier();
    }

    @Override
    public List<ModifierScope> getSupportedScopes()
    {
        return List.of(ModifierScope.FORM);
    }
}
