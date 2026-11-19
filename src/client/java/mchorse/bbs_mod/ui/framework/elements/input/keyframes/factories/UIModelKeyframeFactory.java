package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/** Uses the same available model catalog as the native model-form inspector. */
public final class UIModelKeyframeFactory extends UIStringKeyframeFactory
{
    public UIModelKeyframeFactory(Keyframe<String> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);
        this.scroll.add(new UIButton(UIKeys.FORMS_EDITOR_MODEL_PICK_MODEL, button ->
        {
            UIListOverlayPanel list = new UIListOverlayPanel(UIKeys.FORMS_EDITOR_MODEL_MODELS, value ->
            {
                this.setValue(value);
                this.string.setText(value);
            });
            list.addValues(BBSModClient.getModels().getAvailableKeys());
            list.list.list.sort();
            list.setValue(this.keyframe.getValue());
            UIOverlay.addOverlay(this.getContext(), list);
        }));
    }
}
