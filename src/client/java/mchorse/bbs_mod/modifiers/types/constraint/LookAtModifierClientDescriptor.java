package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.constraint.LookAtModifier;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** How Look At is shown: its name, icon, panel and the names of its tracks. */
public class LookAtModifierClientDescriptor implements IModifierClientDescriptor
{
    @Override
    public Link getTypeId()
    {
        return LookAtModifier.ID;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(LookAtModifier.ID);
    }

    @Override
    public Icon getIcon()
    {
        return Icons.VISIBLE;
    }

    @Override
    public int getMenuAccentColor()
    {
        return 0x8f6f3f;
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
            case ConstraintModifier.TARGET_REPLAY, ConstraintModifier.TARGET_MEMBER, ConstraintModifier.ALONG -> ConstraintLabels.common(paramId);
            case "limit", "offset_x", "offset_y", "offset_z", "travel", "min_x", "max_x", "min_y", "max_y" -> ConstraintLabels.look(paramId);
            case "envelope" -> ConstraintLabels.common("influence");
            default -> IModifierClientDescriptor.super.getAnimatableParamLabel(paramId);
        };
    }

    @Override
    public IKey getDopeParamGroupLabel(String groupId)
    {
        return switch (groupId)
        {
            case "target" -> ConstraintLabels.common(groupId);
            case "offset", "slide" -> ConstraintLabels.look(groupId);
            default -> IModifierClientDescriptor.super.getDopeParamGroupLabel(groupId);
        };
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        return modifier instanceof LookAtModifier ? new UILookAtModifierPanel() : null;
    }
}
