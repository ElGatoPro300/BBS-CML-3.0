package mchorse.bbs_mod.modifiers.types.overlay;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.overlay.OverlayTransformChannels;
import mchorse.bbs_mod.modifiers.overlay.OverlayTransformModifier;
import mchorse.bbs_mod.modifiers.overlay.OverlayTransformModifierType;
import mchorse.bbs_mod.modifiers.overlay.OverlayTransformVariables;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.KeyframeTrackCatalog;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/**
 * Picker presentation for {@link OverlayTransformModifierType}.
 */
public class OverlayTransformModifierClientDescriptor implements IModifierClientDescriptor
{
    @Override
    public Link getTypeId()
    {
        return OverlayTransformModifierType.ID;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(OverlayTransformModifierType.ID);
    }

    @Override
    public Icon getIcon()
    {
        return Icons.ALL_DIRECTIONS;
    }

    @Override
    public int getMenuAccentColor()
    {
        /* The colour of the vanilla track this overlay adds to */
        return KeyframeTrackCatalog.color("transform");
    }

    @Override
    public IKey getIncompatibilityTooltip(ModifierCompatibility compatibility)
    {
        return null;
    }

    /** The label of a channel is its name as a variable: "Translate X", "Scale Y"... */
    @Override
    public IKey getAnimatableParamLabel(String paramId)
    {
        if (OverlayTransformChannels.ALL.contains(paramId))
        {
            return L10n.lang(OverlayTransformVariables.channelNameKey(paramId));
        }

        return IModifierClientDescriptor.super.getAnimatableParamLabel(paramId);
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        return modifier instanceof OverlayTransformModifier ? new UIOverlayTransformModifierPanel() : null;
    }
}
