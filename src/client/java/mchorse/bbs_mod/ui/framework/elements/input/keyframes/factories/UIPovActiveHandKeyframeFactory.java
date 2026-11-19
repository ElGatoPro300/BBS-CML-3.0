package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/** Native item-use state, displayed through localized hand names. */
public final class UIPovActiveHandKeyframeFactory extends UIKeyframeFactory<Integer>
{
    public UIPovActiveHandKeyframeFactory(Keyframe<Integer> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);
        this.scroll.add(new UIButton(() -> this.label(this.keyframe.getValue()).get(), button ->
            this.getContext().replaceContextMenu(menu ->
            {
                for (int hand : new int[] {0, 1, 2}) menu.action(Icons.MORE, this.label(hand), () -> this.setValue(hand));
            })));
    }

    private IKey label(int hand)
    {
        return switch (hand)
        {
            case 1 -> UIKeys.ACTIONS_ITEM_MAIN_HAND;
            case 2 -> UIKeys.HOTBAR.get("offhand");
            default -> UIKeys.GENERAL_NONE;
        };
    }
}
