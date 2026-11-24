package mchorse.bbs_mod.ui.utils.pose;

import mchorse.bbs_mod.cubic.animation.IAnimator;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;

import java.util.ArrayList;
import java.util.List;

/** The action slots of a model form (idle, walking, swipe...), as the editors of the actions list them. */
public final class ActionSlots
{
    private ActionSlots()
    {
    }

    /** The slots of the form, or an empty list when it is not a model form or has no animator yet. */
    public static List<String> of(Form form)
    {
        if (!(form instanceof ModelForm modelForm) || !(FormUtilsClient.getRenderer(modelForm) instanceof ModelFormRenderer renderer))
        {
            return List.of();
        }

        renderer.ensureAnimator(0F);

        IAnimator animator = renderer.getAnimator();

        return animator == null ? List.of() : new ArrayList<>(animator.getActions());
    }
}
