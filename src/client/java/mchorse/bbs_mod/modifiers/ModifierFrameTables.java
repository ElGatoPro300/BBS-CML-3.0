package mchorse.bbs_mod.modifiers;

import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.runtime.ModifierCapabilityCollect;
import mchorse.bbs_mod.modifiers.runtime.ModifierCapabilityTables;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;

/**
 * Reads the tables the colour, glint, material and outline modifiers give a form for the frame that is being drawn: the armed
 * playback frame, or the form defaults on the live clock of its entity when nothing was armed. One walk per form and arming in
 * each frame, shared by every draw that asks (see {@link ModifierCapabilityCollect#of}).
 */
public final class ModifierFrameTables
{
    private ModifierFrameTables()
    {}

    /** @return the tables of {@code form} this frame ({@link ModifierCapabilityTables#NONE} when no modifier reaches it) */
    public static ModifierCapabilityTables of(Form form)
    {
        if (form == null || !ModifiersFeatures.isEnabled())
        {
            return ModifierCapabilityTables.NONE;
        }

        ModifierPlaybackFrame frame = form.modifierPlayback;

        if (!frame.shouldApply(form))
        {
            return ModifierCapabilityTables.NONE;
        }

        return ModifierCapabilityCollect.of(form, BBSPrograms.getColorLimits(), LiveModifierClock.now());
    }
}
