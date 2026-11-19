package mchorse.bbs_mod.modifiers.types.overlay;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsModifier;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsModifierType;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsTrack;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.KeyframeTrackCatalog;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/**
 * Picker presentation for {@link OverlayActionsModifierType}.
 */
public class OverlayActionsModifierClientDescriptor implements IModifierClientDescriptor
{
    @Override
    public Link getTypeId()
    {
        return OverlayActionsModifierType.ID;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(OverlayActionsModifierType.ID);
    }

    @Override
    public Icon getIcon()
    {
        /* The icon of the actions track this overlay adds to */
        return Icons.CONVERT;
    }

    @Override
    public int getMenuAccentColor()
    {
        /* The colour of the family of the actions track */
        return KeyframeTrackCatalog.color("actions");
    }

    @Override
    public IKey getIncompatibilityTooltip(ModifierCompatibility compatibility)
    {
        return null;
    }

    @Override
    public IKey getAnimatableParamLabel(String paramId)
    {
        return OverlayActionsTrack.PARAM.equals(paramId) ? UIKeys.FORMS_EDITORS_MODEL_ACTIONS : IModifierClientDescriptor.super.getAnimatableParamLabel(paramId);
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        return modifier instanceof OverlayActionsModifier ? new UIOverlayActionsModifierPanel() : null;
    }
}
