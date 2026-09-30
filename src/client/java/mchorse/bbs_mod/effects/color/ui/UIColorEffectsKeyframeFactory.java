package mchorse.bbs_mod.effects.color.ui;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

public final class UIColorEffectsKeyframeFactory extends UIKeyframeFactory<ColorEffects>
{
    public UIColorEffectsKeyframeFactory(Keyframe<ColorEffects> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        if (BBSSettings.modelColorEffectsEnabled.get())
        {
            UIColorEffectsEditor controls = new UIColorEffectsEditor(this::setValue);

            controls.setValue(keyframe.getValue());
            this.scroll.add(controls);
        }
        else
        {
            this.scroll.add(UI.label(UIKeys.MODEL_COLOR_EFFECTS_DISABLED));
        }
    }
}
