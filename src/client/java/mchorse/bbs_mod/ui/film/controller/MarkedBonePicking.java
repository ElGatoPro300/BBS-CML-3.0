package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.graphics.window.Window;

import java.util.Set;

/**
 * Decides whether a bone under the cursor of the replay viewport can be hovered or picked
 * while the "marked bones only" setting is on. Shift lifts the filter for one action.
 */
public final class MarkedBonePicking
{
    private MarkedBonePicking()
    {}

    public static boolean allows(Form form, String bone)
    {
        if (!BBSSettings.replayMarkedBonesOnly.get() || Window.isShiftPressed() || !(form instanceof ModelForm modelForm))
        {
            return true;
        }

        ModelInstance model = ModelFormRenderer.getModel(modelForm);
        String group = model == null ? modelForm.model.get() : model.poseGroup;

        if (group == null || group.isEmpty())
        {
            group = model == null ? modelForm.model.get() : model.id;
        }

        Set<String> marked = BBSSettings.poseBoneMarks.marked(group);

        /* A model with no marked bone keeps every bone pickable */
        return marked.isEmpty() || marked.contains(bone);
    }
}
