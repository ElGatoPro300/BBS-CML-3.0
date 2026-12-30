package mchorse.bbs_mod.modifiers.types.bevel;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.bevel.BevelModifier;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** How a Bevel is shown: its name, icon, panel and the names of its tracks. */
public class BevelModifierClientDescriptor implements IModifierClientDescriptor
{
    public static final int MENU_COLOR = 0xc98f5a;

    @Override
    public Link getTypeId()
    {
        return BevelModifier.ID;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(BevelModifier.ID);
    }

    @Override
    public Icon getIcon()
    {
        return Icons.BLOCK;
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
            case "size" -> BevelLabels.own(paramId);
            default -> IModifierClientDescriptor.super.getAnimatableParamLabel(paramId);
        };
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        return modifier instanceof BevelModifier ? new UIBevelModifierPanel() : null;
    }
}
