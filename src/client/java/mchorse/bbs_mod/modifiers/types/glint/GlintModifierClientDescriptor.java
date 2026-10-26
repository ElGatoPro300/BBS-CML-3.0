package mchorse.bbs_mod.modifiers.types.glint;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.glint.GlintModifier;
import mchorse.bbs_mod.modifiers.glint.GlintModifierType;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** Picker presentation and inspector of {@link GlintModifierType}. */
public class GlintModifierClientDescriptor implements IModifierClientDescriptor
{
    public static final int MENU_COLOR = 0xb06af0;

    @Override
    public Link getTypeId()
    {
        return GlintModifierType.ID;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(GlintModifierType.ID);
    }

    @Override
    public Icon getIcon()
    {
        return Icons.FOUR_STAR;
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
            case "intensity":
                return UIGlintModifierPanel.INTENSITY;
            case "speed":
                return UIGlintModifierPanel.SPEED;
            case "scale":
                return UIGlintModifierPanel.SCALE;
            case "angle":
                return UIGlintModifierPanel.ANGLE;
            case "phase":
                return UIGlintModifierPanel.PHASE;
            case "deterministic":
                return UIGlintModifierPanel.DETERMINISTIC;
            case "color_r":
                return L10n.lang("bbs.ui.forms.editors.modifiers.var.color.color_r");
            case "color_g":
                return L10n.lang("bbs.ui.forms.editors.modifiers.var.color.color_g");
            case "color_b":
                return L10n.lang("bbs.ui.forms.editors.modifiers.var.color.color_b");
            case "color_a":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_COLOR_A;
            case "hue":
                return UIGlintModifierPanel.HUE;
            case "rainbow":
                return UIGlintModifierPanel.RAINBOW;
            case "rainbow_speed":
                return UIGlintModifierPanel.RAINBOW_SPEED;
            case "darkness":
                return UIGlintModifierPanel.DARKNESS;
            case GlintModifier.TEXTURE:
                return UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SHAPE_TEXTURE;
            default:
                return IModifierClientDescriptor.super.getAnimatableParamLabel(paramId);
        }
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        if (!(modifier instanceof GlintModifier))
        {
            return null;
        }

        return new UIGlintModifierPanel();
    }
}
