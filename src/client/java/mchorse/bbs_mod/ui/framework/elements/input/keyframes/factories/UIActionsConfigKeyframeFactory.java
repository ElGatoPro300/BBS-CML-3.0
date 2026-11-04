package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.pose.UIActionsConfigEditor;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

public class UIActionsConfigKeyframeFactory extends UIKeyframeFactory<ActionsConfig>
{
    public UIActionsConfigEditor actionsEditor;

    public UIActionsConfigKeyframeFactory(Keyframe<ActionsConfig> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        UIKeyframeSheet sheet = editor != null && editor.getGraph() != null ? editor.getGraph().getSheet(keyframe) : null;
        ModelForm form = sheet != null && sheet.property != null && FormUtils.getForm(sheet.property) instanceof ModelForm modelForm ? modelForm : null;
        this.actionsEditor = new UIActionsConfigEditor(this.keyframe::preNotify, this.keyframe::postNotify);
        this.actionsEditor.setConfigs(keyframe.getValue(), form);

        this.scroll.add(this.actionsEditor);
    }

}
