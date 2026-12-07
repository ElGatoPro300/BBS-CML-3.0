package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.utils.UIModelOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/** Uses the same available model catalog as the native model-form inspector. */
public final class UIModelKeyframeFactory extends UIStringKeyframeFactory
{
    public UIModelKeyframeFactory(Keyframe<String> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);
        this.scroll.add(new UIButton(UIKeys.FORMS_EDITOR_MODEL_PICK_MODEL, button ->
        {
            UIModelOverlayPanel.open(this.getContext(), this.keyframe.getValue(), value ->
            {
                this.setValue(value);
                this.string.setText(value);
            });
        }));
    }
}
