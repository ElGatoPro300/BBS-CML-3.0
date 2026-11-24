package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

public class UIBooleanKeyframeFactory extends UIKeyframeFactory<Boolean>
{
    private UIToggle toggle;

    public UIBooleanKeyframeFactory(Keyframe<Boolean> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        this.toggle = new UIToggle(UIKeys.GENERIC_KEYFRAMES_BOOLEAN_TRUE, (b) -> this.setValue(b.getValue()));
        this.toggle.setValue(keyframe.getValue());

        this.scroll.add(this.toggle);
    }

    /**
     * Removes the primary toggle: the modifier inspector already has the
     * Enabled switch for a parent key, so it would be a second control for the
     * same value.
     */
    public void hidePrimaryValueField()
    {
        if (this.toggle != null && this.toggle.hasParent())
        {
            this.toggle.removeFromParent();
        }
    }

    /**
     * Ensures the primary toggle is visible with a descriptive label above it
     * (expanded modifier param tracks such as {@code enabled}).
     */
    public void showPrimaryValueWithLabel(IKey label)
    {
        if (this.toggle == null || this.scroll == null)
        {
            return;
        }

        if (!this.toggle.hasParent())
        {
            this.scroll.add(this.toggle);
        }

        if (label != null)
        {
            UILabel title = UI.label(label, UIConstants.CONTROL_HEIGHT).labelAnchor(0F, 0.5F);

            this.scroll.addBefore(this.toggle, title);
        }
    }
}
