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

    /** The image is keyed like the numbers but it is not a variable: a rule has no way to write a link. */
    @Override
    public List<String> getAnimatableParams()
    {
        List<String> ids = super.getAnimatableParams();

        ids.add(ColorMaskModifier.TEXTURE);
        ids.add(ColorMaskModifier.REPLAY);

        return ids;
    }

    @Override
    public Modifier create()
    {
        return new ColorMaskModifier();
    }

    @Override
    public List<ModifierScope> getSupportedScopes()
    {
        return List.of(ModifierScope.FORM, ModifierScope.LIMB);
    }

    /** The strength of a mask is already that: how much its effects are seen, down to nothing. */
    @Override
    public boolean supportsEnvelope()
    {
        return false;
    }

    /** In the Limb scope a mask only weighs on the limbs it names, so a form with none gives it nothing to cover. */
    @Override
    public boolean needsLimbsInLimbScope()
    {
        return true;
    }
}
