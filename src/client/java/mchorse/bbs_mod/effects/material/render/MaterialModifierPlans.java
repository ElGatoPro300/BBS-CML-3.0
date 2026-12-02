package mchorse.bbs_mod.effects.material.render;

import mchorse.bbs_mod.effects.color.render.ColorModifierPlans;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.material.MaterialTable;
import mchorse.bbs_mod.modifiers.runtime.MaterialPlayback;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;

/**
 * Reads the Material modifiers of a form for the frame being drawn, mirroring {@code GlintModifierPlans}.
 */
public final class MaterialModifierPlans
{
    private MaterialModifierPlans()
    {}

    public static MaterialTable tableOf(Form form)
    {
        if (form == null || !ModifiersFeatures.isEnabled())
        {
            return null;
        }

        ModifierPlaybackFrame frame = form.modifierPlayback;

        if (!frame.shouldApply(form))
        {
            return null;
        }

        if (frame.isExplicit())
        {
            return MaterialPlayback.collect(form, frame.getContext(), frame.getMaps(), frame.getTick(), frame.getContextModifiers());
        }

        return MaterialPlayback.collect(form, ModifierKeyframeContext.FORM_DEFAULTS, null, ColorModifierPlans.clientTick(), null);
    }
}
