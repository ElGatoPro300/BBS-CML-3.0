package mchorse.bbs_mod.modifiers.types.array;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.array.ArrayModifier;
import mchorse.bbs_mod.modifiers.array.ArrayModifierType;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/**
 * Picker presentation for {@link ArrayModifierType}.
 */
public class ArrayModifierClientDescriptor implements IModifierClientDescriptor
{
    public static final int MENU_COLOR = 0x8e6fd8;

    @Override
    public Link getTypeId()
    {
        return ArrayModifierType.ID;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(ArrayModifierType.ID);
    }

    @Override
    public Icon getIcon()
    {
        return Icons.ALL_DIRECTIONS;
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
            case "delay":
                return UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_DELAY;
            case "min_opacity":
                return UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_MIN_OPACITY;
            case "fade_in":
                return UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_FADE_IN;
            case "reverse_opacity":
                return UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_REVERSE_OPACITY;
            case "fit_type":
                return UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_FIT_TYPE;
            case "count":
                return UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_COUNT;
            case "offset_space":
                return UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_SPACE;
            case "delay_position":
                return UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_DELAY_POSITION;
            case "later_use_copy_time":
                return UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_LATER_COPY_TIME;
            case "shadows":
                return UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SHADOWS;
            case "propagate":
                return UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_PROPAGATE;
            case "object_replay":
                return UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_OBJECT;
            case "object_mode":
                return UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_OBJECT_MODE;
            case "object_member":
                return UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_OBJECT_MEMBER;
            case "length":
                return UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_LENGTH;
            case "relative_x":
                return UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_RELATIVE_X;
            case "relative_y":
                return UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_RELATIVE_Y;
            case "relative_z":
                return UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_RELATIVE_Z;
            case "constant_x":
                return UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_CONSTANT_X;
            case "constant_y":
                return UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_CONSTANT_Y;
            case "constant_z":
                return UIKeys.FORMS_EDITORS_MODIFIERS_ARRAY_CONSTANT_Z;
            default:
                return IModifierClientDescriptor.super.getAnimatableParamLabel(paramId);
        }
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        return modifier instanceof ArrayModifier ? new UIArrayModifierPanel() : null;
    }
}
