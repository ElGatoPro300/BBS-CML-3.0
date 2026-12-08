package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifierFrameTables;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;

/** Reads the colour modifiers of a form for the frame that is being drawn, the way the pose of a form reads its modifiers. */
public final class ColorModifierPlans
{
    private ColorModifierPlans()
    {}

    /**
     * @return the plan the colour modifiers that reach {@code form} make for this frame (the armed playback frame, or the
     *         form defaults when nothing was armed); {@link ColorPassPlan#EMPTY} when none colours anything
     */
    public static ColorPassPlan planOf(Form form)
    {
        return ModifierFrameTables.of(form).color();
    }
}
