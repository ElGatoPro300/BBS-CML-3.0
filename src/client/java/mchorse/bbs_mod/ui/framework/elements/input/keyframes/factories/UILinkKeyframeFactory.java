package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

public class UILinkKeyframeFactory extends UIKeyframeFactory<Link>
{
    public UILinkKeyframeFactory(Keyframe<Link> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        UIButton pick = new UIButton(UIKeys.GENERIC_KEYFRAMES_LINK_PICK_TEXTURE, (b) ->
        {
            UITexturePicker.open(this.getContext(), this.keyframe.getValue(), (l) ->
            {
                this.editor.getGraph().setValue(l, true);
            });
        });

        if (editor.defaultLink == null)
        {
            this.scroll.add(pick);
        }
        else
        {
            /* A track whose default image has a value of its own: the X changes this key to it (the key stays) */
            UIElement row = new UIElement().h(20);
            UIIcon clear = new UIIcon(Icons.CLOSE, (b) -> this.editor.getGraph().setValue(this.editor.defaultLink, true));

            clear.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_CLEAR_TEXTURE);
            pick.relative(row).xy(0, 0).w(1F, -22).h(20);
            clear.relative(row).x(1F, -20).y(0).wh(20, 20);
            row.add(pick, clear);
            this.scroll.add(row);
        }

        UITextureTweenControls.appendControls(this.scroll, keyframe, editor);
    }
}
