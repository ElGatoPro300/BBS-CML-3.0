package mchorse.bbs_mod.effects.pbr.render;

import mchorse.bbs_mod.effects.color.render.ColorModifierPlans;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.pbr.PbrTable;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;
import mchorse.bbs_mod.modifiers.runtime.PbrPlayback;

/**
 * Reads the PBR modifiers of a form for the frame being drawn, mirroring {@code GlintModifierPlans}.
 */
public final class PbrModifierPlans
{
    private PbrModifierPlans()
    {}

    public static PbrTable tableOf(Form form)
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
            return PbrPlayback.collect(form, frame.getContext(), frame.getMaps(), frame.getTick(), frame.getContextModifiers());
        }

        return PbrPlayback.collect(form, ModifierKeyframeContext.FORM_DEFAULTS, null, ColorModifierPlans.clientTick(), null);
    }
}
