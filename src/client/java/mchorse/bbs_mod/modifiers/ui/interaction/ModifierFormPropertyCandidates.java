package mchorse.bbs_mod.modifiers.ui.interaction;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayBindingFormCompat;

import java.util.ArrayList;
import java.util.List;

/**
 * Form-editor PROPERTIES picker: paths whose overlay provider supports Replay.
 */
public final class ModifierFormPropertyCandidates
{
    private ModifierFormPropertyCandidates()
    {
    }

    public static List<String> collect(Form form)
    {
        List<String> out = new ArrayList<>();

        if (form == null)
        {
            return out;
        }

        for (String path : FormUtils.collectPropertyPaths(form))
        {
            if (isOverlayable(form, path))
            {
                out.add(path);
            }
        }

        return out;
    }

    public static boolean isOverlayable(Form form, String path)
    {
        /* Picker paths are positional (as listed by FormUtils); compare the Value itself. */
        return ModifierReplayBindingFormCompat.isOverlayableProperty(FormUtils.getProperty(form, path));
    }
}
