package mchorse.bbs_mod.modifiers.types.overlay;

import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;

/**
 * Inspector for {@link mchorse.bbs_mod.modifiers.overlay.OverlayActionsModifier}. It holds no value of its own besides its switch:
 * the overrides are keys of the track under the modifier in the timeline. It has no envelope, scope or limb list (the actions
 * belong to the form that owns the modifier), so it shows the switch alone, like a modifier that only declares data.
 */
public class UIOverlayActionsModifierPanel extends UIModifierPanel
{
    public UIOverlayActionsModifierPanel()
    {
        this.mountLayout();
    }

    @Override
    protected boolean usesTargetChrome()
    {
        return false;
    }

    @Override
    protected void fillTypeFields()
    {
    }
}
