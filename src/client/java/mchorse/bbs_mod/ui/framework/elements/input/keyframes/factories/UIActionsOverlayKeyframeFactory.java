package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.cubic.animation.ActionsOverlay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.pose.UIActionsOverlayEditor;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/** The key of an Action Overlay track: the slots of the actions and, per slot, the fields it overrides. */
public class UIActionsOverlayKeyframeFactory extends UIKeyframeFactory<ActionsOverlay>
{
    public UIActionsOverlayEditor overlayEditor;

    public UIActionsOverlayKeyframeFactory(Keyframe<ActionsOverlay> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        UIKeyframeSheet sheet = editor != null && editor.getGraph() != null ? editor.getGraph().getSheet(keyframe) : null;
        ModelForm form = sheet != null && sheet.property != null && FormUtils.getForm(sheet.property) instanceof ModelForm modelForm ? modelForm : null;

        this.overlayEditor = new UIActionsOverlayEditor(this.keyframe::preNotify, this.keyframe::postNotify);
        this.overlayEditor.setOverlay(keyframe.getValue(), form);

        this.scroll.add(this.overlayEditor);
    }
}
