package mchorse.bbs_mod.modifiers.types.overlay;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.ui.UIKeys;

/**
 * Inspector for {@link mchorse.bbs_mod.modifiers.overlay.OverlayPoseModifier}. It holds no value of its own: the pose is keyed in
 * the tracks under the modifier in the timeline, and this panel chooses which tracks there are. In the Form scope they are the
 * ones of every bone of the form; in the Limb scope, called Tracks here, the list ticks the forms and bones that have one, and the
 * first row of each form, the Pose base, ticks the track of its whole pose.
 */
public class UIOverlayPoseModifierPanel extends UIModifierPanel
{
    public UIOverlayPoseModifierPanel()
    {
        this.mountLayout();
    }

    @Override
    protected IKey limbScopeLabel()
    {
        return UIKeys.FORMS_EDITORS_MODIFIERS_TRACKS;
    }

    @Override
    protected IKey limbSelfLabel()
    {
        return UIKeys.FORMS_EDITORS_MODIFIERS_POSE_BASE;
    }

    @Override
    protected void fillTypeFields()
    {
    }
}
