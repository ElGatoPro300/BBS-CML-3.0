package mchorse.bbs_mod.modifiers.types.shake;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/**
 * Picker presentation for {@link ShakeModifierType} (matches camera shake clip accent).
 */
public class ShakeModifierClientDescriptor implements IModifierClientDescriptor
{
    public static final int MENU_COLOR = 0x159e64;

    @Override
    public Link getTypeId()
    {
        return ShakeModifierType.ID;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(ShakeModifierType.ID);
    }

    @Override
    public Icon getIcon()
    {
        return Icons.EXCHANGE;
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
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        if (!(modifier instanceof ShakeModifier))
        {
            return null;
        }

        return new UIShakeModifierPanel();
    }
}
