package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.constraint.SplineIkModifier;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** How Spline IK is shown: its name, icon, panel and the names of its tracks. */
public class SplineIkModifierClientDescriptor implements IModifierClientDescriptor
{
    @Override
    public Link getTypeId()
    {
        return SplineIkModifier.ID;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(SplineIkModifier.ID);
    }

    @Override
    public Icon getIcon()
    {
        return Icons.IK;
    }

    @Override
    public int getMenuAccentColor()
    {
        return 0x3f6f8f;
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
            case ConstraintModifier.TARGET_REPLAY, ConstraintModifier.TARGET_MEMBER -> ConstraintLabels.path(paramId);
            case "keep_place", "stretch", "even", "point_size", "twist" -> ConstraintLabels.spline(paramId);
            case "envelope" -> ConstraintLabels.common("influence");
            default -> IModifierClientDescriptor.super.getAnimatableParamLabel(paramId);
        };
    }

    @Override
    public IKey getDopeParamGroupLabel(String groupId)
    {
        return groupId.equals("target") ? UIKeys.FORMS_PATH_TITLE : IModifierClientDescriptor.super.getDopeParamGroupLabel(groupId);
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        return modifier instanceof SplineIkModifier ? new UISplineIkModifierPanel() : null;
    }
}
