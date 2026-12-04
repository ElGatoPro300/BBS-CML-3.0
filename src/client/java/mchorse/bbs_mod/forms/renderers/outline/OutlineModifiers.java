package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifierFrameTables;
import mchorse.bbs_mod.modifiers.outline.OutlineStyle;
import mchorse.bbs_mod.modifiers.outline.OutlineTable;

/** Reads the Outline modifiers of a form for the frame that is being drawn, the way the pose of a form reads its modifiers. */
final class OutlineModifiers
{
    private OutlineModifiers()
    {}

    /**
     * @return the table the Outline modifiers that reach {@code form} make for this frame (the armed playback frame, or
     *         the form defaults when nothing was armed), or {@code null} when none outlines anything
     */
    static OutlineTable tableOf(Form form)
    {
        return ModifierFrameTables.of(form).outline();
    }

    /** @return the style the modifiers give the whole form, or {@code null} */
    static OutlineStyle formStyle(Form form)
    {
        OutlineTable table = tableOf(form);

        return table == null ? null : table.formStyle();
    }
}
