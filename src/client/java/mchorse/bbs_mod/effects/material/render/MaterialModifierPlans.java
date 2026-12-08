package mchorse.bbs_mod.effects.material.render;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifierFrameTables;
import mchorse.bbs_mod.modifiers.material.MaterialTable;

/**
 * Reads the Material modifiers of a form for the frame being drawn, mirroring {@code GlintModifierPlans}.
 */
public final class MaterialModifierPlans
{
    private MaterialModifierPlans()
    {}

    public static MaterialTable tableOf(Form form)
    {
        return ModifierFrameTables.of(form).material();
    }
}
