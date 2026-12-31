package mchorse.bbs_mod.modifiers.types.smear;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.smear.SmearModifier;
import mchorse.bbs_mod.modifiers.types.motion.MotionLabels;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** How a Smear Frames is shown: its name, icon, panel and the names of its tracks. */
public class SmearModifierClientDescriptor implements IModifierClientDescriptor
{
    public static final int MENU_COLOR = 0xe0703a;

    @Override
    public Link getTypeId()
    {
        return SmearModifier.ID;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(SmearModifier.ID);
    }

    @Override
    public Icon getIcon()
    {
        return Icons.ONION_SKIN;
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
        IKey shared = MotionLabels.param(paramId);

        if (shared != null)
        {
            return shared;
        }

        if (SmearModifier.PATTERN_PARAMS.contains(paramId))
        {
            return SmearLabels.own(paramId);
        }

        return switch (paramId)
        {
            case "max_length", "lead", "squash", "entry_time", "noise", "noise_scale_x", "noise_scale_y", "noise_scale_z", "dissolve", "dissolve_start" -> SmearLabels.own(paramId);
            case "copy_reach" -> SmearLabels.own("copies_reach");
            case "copy_max_separation" -> UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_MAX_SEPARATION;
            case "copy_dissolve" -> SmearLabels.own("copies_dissolve");
            case "copy_opacity" -> SmearLabels.own("copies_opacity");
            case "copy_scale_x", "copy_scale_y", "copy_scale_z", "copy_min_speed", "copy_speed_fade", "copy_min_turn", "copy_turn_fade" -> SmearLabels.own(paramId.replace("copy_", "copies_"));
            case "block_size" -> SmearLabels.blockSize();
            case "seed" -> SmearLabels.seed();
            default -> IModifierClientDescriptor.super.getAnimatableParamLabel(paramId);
        };
    }

    @Override
    public IKey getDopeParamGroupLabel(String groupId)
    {
        IKey shared = switch (groupId)
        {
            case "ragged", "dissolve_pattern" -> SmearLabels.own(groupId);
            case "copies" -> UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_SECTION_COPIES;
            default -> MotionLabels.group(groupId);
        };

        return shared == null ? IModifierClientDescriptor.super.getDopeParamGroupLabel(groupId) : shared;
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        return modifier instanceof SmearModifier ? new UISmearModifierPanel() : null;
    }
}
