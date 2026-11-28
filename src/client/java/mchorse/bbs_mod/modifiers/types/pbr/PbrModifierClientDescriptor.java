package mchorse.bbs_mod.modifiers.types.pbr;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.pbr.PbrModifier;
import mchorse.bbs_mod.modifiers.pbr.PbrModifierType;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/**
 * Client descriptor for {@link PbrModifierType}: menu entry, accent color,
 * parameter labels, and inspector panel factory.
 */
public class PbrModifierClientDescriptor implements IModifierClientDescriptor
{
    public static final int MENU_COLOR = 0x4fb3d9;

    @Override
    public Link getTypeId()
    {
        return PbrModifierType.ID;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(PbrModifierType.ID);
    }

    @Override
    public Icon getIcon()
    {
        return Icons.MATERIAL;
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
        switch (paramId)
        {
            case "smoothness":
                return L10n.lang("bbs.ui.forms.editors.modifiers.var.pbr.smoothness");
            case "metallic":
                return L10n.lang("bbs.ui.forms.editors.modifiers.var.pbr.metallic");
            case "sss":
                return L10n.lang("bbs.ui.forms.editors.modifiers.var.pbr.sss");
            case "emission":
                return L10n.lang("bbs.ui.forms.editors.modifiers.var.pbr.emission");
            case "relief":
                return L10n.lang("bbs.ui.forms.editors.modifiers.var.pbr.relief");
            default:
                return IModifierClientDescriptor.super.getAnimatableParamLabel(paramId);
        }
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        if (!(modifier instanceof PbrModifier))
        {
            return null;
        }

        return new UIPbrModifierPanel();
    }
}
