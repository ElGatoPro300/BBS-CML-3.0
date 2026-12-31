package mchorse.bbs_mod.modifiers.types.spring;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.spring.SpringModifier;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** How a Spring is shown: its name, icon, panel and the names of its tracks. */
public class SpringModifierClientDescriptor implements IModifierClientDescriptor
{
    public static final int MENU_COLOR = 0x3aa6a0;

    @Override
    public Link getTypeId()
    {
        return SpringModifier.ID;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(SpringModifier.ID);
    }

    @Override
    public Icon getIcon()
    {
        return Icons.PHYSICS;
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
            case "speed", "bounce", "position_x", "position_y", "position_z", "turn", "size", "max_distance", "chain_delay" -> SpringLabels.own(paramId);
            default -> IModifierClientDescriptor.super.getAnimatableParamLabel(paramId);
        };
    }

    @Override
    public IKey getDopeParamGroupLabel(String groupId)
    {
        return groupId.equals("position") ? SpringLabels.own(groupId) : IModifierClientDescriptor.super.getDopeParamGroupLabel(groupId);
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        return modifier instanceof SpringModifier ? new UISpringModifierPanel() : null;
    }
}
