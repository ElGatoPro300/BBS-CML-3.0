package mchorse.bbs_mod.modifiers.ui.interaction;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.utils.keyframes.factories.IOverlayChannelProvider;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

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
        if (path == null || path.isEmpty())
        {
            return false;
        }

        BaseValueBasic property = FormUtils.getProperty(form, path);

        if (property == null || !property.isVisible())
        {
            return false;
        }

        IOverlayChannelProvider provider = KeyframeFactories.resolveOverlayProvider(property);

        return provider != null && provider.supportsKeyframeOverlay();
    }
}
