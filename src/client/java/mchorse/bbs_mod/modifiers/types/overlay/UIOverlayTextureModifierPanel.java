package mchorse.bbs_mod.modifiers.types.overlay;

import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;

/**
 * Inspector for {@link mchorse.bbs_mod.modifiers.overlay.OverlayTextureModifier}. It holds no value of its own: the images are
 * keyed in the tracks under the modifier in the timeline, and the scope chooses which forms there are tracks for.
 */
public class UIOverlayTextureModifierPanel extends UIModifierPanel
{
    public UIOverlayTextureModifierPanel()
    {
        this.mountLayout();
    }

    /** The Limb scope of this type lists the forms and the body parts: a bone has no texture of its own. */
    @Override
    protected boolean listsBones()
    {
        return false;
    }

    @Override
    protected void fillTypeFields()
    {
    }
}
