package mchorse.bbs_mod.modifiers.types.outline;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibilityReason;
import mchorse.bbs_mod.modifiers.outline.OutlineModifier;
import mchorse.bbs_mod.modifiers.outline.OutlineModifierType;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** Picker presentation and inspector of {@link OutlineModifierType}. */
public class OutlineModifierClientDescriptor implements IModifierClientDescriptor
{
    public static final int MENU_COLOR = 0xd6a023;

    @Override
    public Link getTypeId()
    {
        return OutlineModifierType.ID;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(OutlineModifierType.ID);
    }

    @Override
    public Icon getIcon()
    {
        return Icons.OUTLINE;
    }

    @Override
    public int getMenuAccentColor()
    {
        return MENU_COLOR;
    }

    @Override
    public IKey getIncompatibilityTooltip(ModifierCompatibility compatibility)
    {
        return compatibility.reason == ModifierCompatibilityReason.INCOMPATIBLE_FORM_TYPE ? UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_INCOMPATIBLE_PARTICLE : null;
    }

    @Override
    public IKey getAnimatableParamLabel(String paramId)
    {
        switch (paramId)
        {
            case "color_r":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_COLOR_R;
            case "color_g":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_COLOR_G;
            case "color_b":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_COLOR_B;
            case "color_a":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_COLOR_A;
            case "thickness":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_THICKNESS;
            case "rainbow":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_RAINBOW;
            case "rainbow_speed":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_RAINBOW_SPEED;
            case "rainbow_scale":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_RAINBOW_SCALE;
            default:
                return IModifierClientDescriptor.super.getAnimatableParamLabel(paramId);
        }
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        if (!(modifier instanceof OutlineModifier))
        {
            return null;
        }

        return new UIOutlineModifierPanel();
    }
}
