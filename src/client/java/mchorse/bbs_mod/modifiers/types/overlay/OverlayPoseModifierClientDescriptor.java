package mchorse.bbs_mod.modifiers.types.overlay;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.overlay.OverlayPoseModifier;
import mchorse.bbs_mod.modifiers.overlay.OverlayPoseModifierType;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.KeyframeTrackCatalog;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/**
 * Picker presentation for {@link OverlayPoseModifierType}.
 */
public class OverlayPoseModifierClientDescriptor implements IModifierClientDescriptor
{
    @Override
    public Link getTypeId()
    {
        return OverlayPoseModifierType.ID;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(OverlayPoseModifierType.ID);
    }

    @Override
    public Icon getIcon()
    {
        return Icons.POSE;
    }

    @Override
    public int getMenuAccentColor()
    {
        /* The colour of the vanilla track this overlay adds to */
        return KeyframeTrackCatalog.color("pose");
    }

    @Override
    public IKey getIncompatibilityTooltip(ModifierCompatibility compatibility)
    {
        return null;
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        return modifier instanceof OverlayPoseModifier ? new UIOverlayPoseModifierPanel() : null;
    }
}
