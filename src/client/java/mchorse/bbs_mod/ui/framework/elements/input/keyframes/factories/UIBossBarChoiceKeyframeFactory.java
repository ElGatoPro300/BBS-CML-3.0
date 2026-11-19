package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.client.hud.BossBarTracks;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/** Shares the boss-bar inspector's localized vanilla palette and segmentation choices. */
public final class UIBossBarChoiceKeyframeFactory extends UIKeyframeFactory<Double>
{
    public UIBossBarChoiceKeyframeFactory(Keyframe<Double> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);
        String property = editor.getGraph().getSheet(keyframe).channel.getParent().getId();
        this.scroll.add(new UIButton(() -> BossBarTracks.optionLabel(property, this.keyframe.getValue().intValue()).get(), button ->
            this.getContext().replaceContextMenu(menu ->
            {
                int count = property.equals("palette") ? 7 : 5;
                for (int i = 0; i < count; i++)
                {
                    int selected = i;
                    menu.action(Icons.MORE, BossBarTracks.optionLabel(property, i), () -> this.setValue((double) selected));
                }
            })));
    }
}
