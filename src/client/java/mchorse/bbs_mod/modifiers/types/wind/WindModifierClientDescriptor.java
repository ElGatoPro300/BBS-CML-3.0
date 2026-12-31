package mchorse.bbs_mod.modifiers.types.wind;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.wind.WindModifier;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** How a Wind is shown: its name, icon, panel and the names of its tracks. */
public class WindModifierClientDescriptor implements IModifierClientDescriptor
{
    public static final int MENU_COLOR = 0x7fb8d9;

    @Override
    public Link getTypeId()
    {
        return WindModifier.ID;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(WindModifier.ID);
    }

    @Override
    public Icon getIcon()
    {
        return Icons.CURVES;
    }

    @Override
    public int getMenuAccentColor()
    {
        return MENU_COLOR;
    }

    @Override
    public IKey getIncompatibilityTooltip(ModifierCompatibility compatibility)
    {
        return null;
    }

    @Override
    public IKey getAnimatableParamLabel(String paramId)
    {
        return switch (paramId)
        {
            case "strength", "direction", "speed", "gusts", "height" -> WindLabels.own(paramId);
            default -> IModifierClientDescriptor.super.getAnimatableParamLabel(paramId);
        };
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        return modifier instanceof WindModifier ? new UIWindModifierPanel() : null;
    }
}
