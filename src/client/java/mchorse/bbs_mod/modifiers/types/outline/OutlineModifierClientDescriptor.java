package mchorse.bbs_mod.modifiers.types.outline;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.outline.OutlineModifier;
import mchorse.bbs_mod.modifiers.outline.OutlineModifierType;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradientStops;
import mchorse.bbs_mod.modifiers.outlinepercube.OutlinePerCube;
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
        return null;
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
            case OutlinePerCube.PARAM:
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_PER_CUBE_TRACK;
            case "rainbow":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_RAINBOW;
            case "rainbow_speed":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_RAINBOW_SPEED;
            case "rainbow_scale":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_RAINBOW_SCALE;
            case "deterministic":
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_DETERMINISTIC;
            case OutlineModifier.GRADIENT_SCALE:
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GRADIENT_ROW.get("scale");
            case OutlineModifier.GRADIENT_ANGLE:
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GRADIENT_ROW.get("angle");
            case OutlineModifier.GRADIENT_OFFSET:
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GRADIENT_ROW.get("offset");
            default:
                break;
        }

        /* A track of a color of the gradient, inside the subgroup of its color: the channel, or the position */
        if (OutlineGradientStops.stopOf(paramId) >= 0)
        {
            String part = paramId.substring(paramId.lastIndexOf('_') + 1);

            switch (part)
            {
                case "r":
                    return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_COLOR_R;
                case "g":
                    return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_COLOR_G;
                case "b":
                    return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_COLOR_B;
                case "a":
                    return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_COLOR_A;
                default:
                    return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_POSITION;
            }
        }

        return IModifierClientDescriptor.super.getAnimatableParamLabel(paramId);
    }

    @Override
    public IKey getDopeParamGroupLabel(String groupId)
    {
        if (OutlineModifierType.GROUP_GRADIENT_TRANSFORM.equals(groupId))
        {
            return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_SECTION;
        }

        for (int stop = 0; stop < OutlineGradient.MAX_STOPS; stop++)
        {
            if (OutlineModifierType.gradientGroupId(stop).equals(groupId))
            {
                return UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_COLOR.format(stop + 1);
            }
        }

        return IModifierClientDescriptor.super.getDopeParamGroupLabel(groupId);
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
