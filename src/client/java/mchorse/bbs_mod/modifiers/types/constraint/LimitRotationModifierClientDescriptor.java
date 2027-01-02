package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.constraint.LimitRotationModifier;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** How Limit Rotation is shown: its name, icon, panel and the names of its tracks. */
public class LimitRotationModifierClientDescriptor implements IModifierClientDescriptor
{
    @Override
    public Link getTypeId()
    {
        return LimitRotationModifier.ID;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(LimitRotationModifier.ID);
    }

    @Override
    public Icon getIcon()
    {
        return Icons.LOCKED;
    }

    @Override
    public int getMenuAccentColor()
    {
        return 0x8f3f4f;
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
            case "limit_x", "min_x", "max_x", "limit_y", "min_y", "max_y", "limit_z", "min_z", "max_z" -> ConstraintLabels.limit(paramId);
            case "envelope" -> ConstraintLabels.common("influence");
            default -> IModifierClientDescriptor.super.getAnimatableParamLabel(paramId);
        };
    }

    @Override
    public IKey getDopeParamGroupLabel(String groupId)
    {
        return switch (groupId)
        {
            case "axis_x" -> UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_AXIS.format(UIKeys.GENERAL_X);
            case "axis_y" -> UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_AXIS.format(UIKeys.GENERAL_Y);
            case "axis_z" -> UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_AXIS.format(UIKeys.GENERAL_Z);
            default -> IModifierClientDescriptor.super.getDopeParamGroupLabel(groupId);
        };
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        return modifier instanceof LimitRotationModifier ? new UILimitRotationModifierPanel() : null;
    }
}
