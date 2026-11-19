package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.film.replays.pov.actions.PovText;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextarea;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/** Text remains readable/editable; opening an unchanged key preserves its rich/translation component. */
public final class UIPovTextKeyframeFactory extends UIKeyframeFactory<PovText>
{
    public UIPovTextKeyframeFactory(Keyframe<PovText> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);
        UITextarea<?> text = new UITextarea<>(value ->
            this.setValue(value.equals(this.keyframe.getValue().plain()) ? this.keyframe.getValue() : new PovText("", value)));
        text.setText(keyframe.getValue().plain());
        text.h(150).tooltip(UIKeys.ACTIONS_CHAT_MESSAGE);
        this.scroll.add(text);
    }
}
