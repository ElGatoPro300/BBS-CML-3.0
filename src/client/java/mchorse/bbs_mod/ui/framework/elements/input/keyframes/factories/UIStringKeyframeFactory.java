package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.modifiers.color.ColorMaskModifier;
import mchorse.bbs_mod.modifiers.types.color.ReplayChoice;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

public class UIStringKeyframeFactory extends UIKeyframeFactory<String>
{
    private UITextbox string;
    private UIButton replay;

    public UIStringKeyframeFactory(Keyframe<String> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        /* The track of the replay a colour mask follows holds a uid: it is chosen from the replays of the film, not typed */
        if (keyframe.getParent() instanceof KeyframeChannel<?> channel && channel.getId().endsWith("/" + ColorMaskModifier.REPLAY))
        {
            this.replay = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_REPLAY_NONE, (b) ->
                ReplayChoice.open(b.getContext(), ReplayChoice.filmOf(b.getContext()), (uid) ->
                {
                    this.setValue(uid);
                    b.label = ReplayChoice.label(ReplayChoice.filmOf(b.getContext()), uid);
                }));

            this.scroll.add(this.replay);

            return;
        }

        this.string = new UITextbox(1000, this::setValue);
        this.string.setText(keyframe.getValue());

        this.scroll.add(this.string);
    }
}
