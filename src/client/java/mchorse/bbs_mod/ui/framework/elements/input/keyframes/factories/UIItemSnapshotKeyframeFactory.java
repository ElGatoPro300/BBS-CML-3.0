package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.client.hud.HotbarClientItems;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIItemStack;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/** The encoded item representation stays in persistence; users edit a native item picker. */
public final class UIItemSnapshotKeyframeFactory extends UIKeyframeFactory<String>
{
    public UIItemSnapshotKeyframeFactory(Keyframe<String> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        UIItemStack item = new UIItemStack(stack -> this.setValue(HotbarClientItems.encode(stack)));
        item.setStack(HotbarClientItems.decode(keyframe.getValue()));
        this.scroll.add(item);
    }
}
