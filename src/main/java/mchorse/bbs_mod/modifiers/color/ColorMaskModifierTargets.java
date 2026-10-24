package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.model.Modifier;

import java.util.ArrayList;
import java.util.List;

/** The modifiers a Color Mask may point at. */
public final class ColorMaskModifierTargets
{
    private ColorMaskModifierTargets()
    {
    }

    /** The colour effects among {@code host}, in stack order: the ones a mask can restrict. */
    public static List<Modifier> candidates(List<Modifier> host)
    {
        List<Modifier> out = new ArrayList<>();

        for (Modifier modifier : host)
        {
            if (modifier instanceof ColorModifier color && color.canBeMasked())
            {
                out.add(modifier);
            }
        }

        return out;
    }
}
