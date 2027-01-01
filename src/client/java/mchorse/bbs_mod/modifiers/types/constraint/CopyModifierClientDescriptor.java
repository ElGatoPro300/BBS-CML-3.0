package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.constraint.CopyKind;
import mchorse.bbs_mod.modifiers.constraint.CopyModifier;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;

/** How each of the constraints that copy is shown: its name, icon, panel and the names of its tracks. */
public class CopyModifierClientDescriptor implements IModifierClientDescriptor
{
    private final Link id;
    private final CopyKind kind;
    private final Icon icon;

    public CopyModifierClientDescriptor(Link id, CopyKind kind, Icon icon)
    {
        this.id = id;
        this.kind = kind;
        this.icon = icon;
    }

    @Override
    public Link getTypeId()
    {
        return this.id;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(this.id);
    }

    @Override
    public Icon getIcon()
    {
        return this.icon;
    }

    @Override
    public int getMenuAccentColor()
    {
        return 0x6f4f8f;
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
            case "offset_x", "offset_y", "offset_z" -> ConstraintLabels.copy(paramId);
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
            case "offset" -> ConstraintLabels.copy(groupId);
            default -> IModifierClientDescriptor.super.getDopeParamGroupLabel(groupId);
        };
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        return modifier instanceof CopyModifier ? new UICopyModifierPanel(this.kind) : null;
    }
}
