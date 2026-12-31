package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.constraint.FollowPathModifier;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** How Follow Path is shown: its name, icon, panel and the names of its tracks. */
public class FollowPathModifierClientDescriptor implements IModifierClientDescriptor
{
    @Override
    public Link getTypeId()
    {
        return FollowPathModifier.ID;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(FollowPathModifier.ID);
    }

    @Override
    public Icon getIcon()
    {
        return Icons.CURVES;
    }

    @Override
    public int getMenuAccentColor()
    {
        return 0x3f8f6b;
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
            case ConstraintModifier.TARGET_REPLAY, ConstraintModifier.TARGET_MEMBER, "progress", "distance", "follow", "point_size", "offset_x", "offset_y", "offset_z" -> ConstraintLabels.path(paramId);
            case "envelope" -> ConstraintLabels.common("influence");
            default -> IModifierClientDescriptor.super.getAnimatableParamLabel(paramId);
        };
    }

    @Override
    public IKey getDopeParamGroupLabel(String groupId)
    {
        return switch (groupId)
        {
            case "target" -> UIKeys.FORMS_PATH_TITLE;
            case "offset" -> ConstraintLabels.path(groupId);
            default -> IModifierClientDescriptor.super.getDopeParamGroupLabel(groupId);
        };
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        return modifier instanceof FollowPathModifier ? new UIFollowPathModifierPanel() : null;
    }
}
