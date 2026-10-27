package mchorse.bbs_mod.effects.glint.render;

import mchorse.bbs_mod.effects.color.render.ColorModifierPlans;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.runtime.GlintPlayback;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;

/** Reads the Glint modifiers of a form for the frame that is being drawn, the way the colour plan reads its modifiers. */
public final class GlintModifierPlans
{
    private GlintModifierPlans()
    {}

    /**
     * @return the glints the modifiers that reach {@code form} draw this frame (the armed playback frame, or the form
     *         defaults when nothing was armed); {@code null} when none draws anything
     */
    public static GlintTable tableOf(Form form)
    {
        if (!ModifiersFeatures.isEnabled())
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
            return GlintPlayback.collect(form, frame.getContext(), frame.getMaps(), frame.getTick(), frame.getContextModifiers(), frame.getRealTick());
        }

        return GlintPlayback.collect(form, ModifierKeyframeContext.FORM_DEFAULTS, null, ColorModifierPlans.clientTick(), null);
    }
}
