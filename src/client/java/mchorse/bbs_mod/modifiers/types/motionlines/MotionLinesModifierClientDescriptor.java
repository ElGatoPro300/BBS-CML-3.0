package mchorse.bbs_mod.modifiers.types.motionlines;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.motionlines.MotionLinesModifier;
import mchorse.bbs_mod.modifiers.types.motion.MotionLabels;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** How a Motion Lines is shown: its name, icon, panel and the names of its tracks. */
public class MotionLinesModifierClientDescriptor implements IModifierClientDescriptor
{
    public static final int MENU_COLOR = 0xd9a93a;

    @Override
    public Link getTypeId()
    {
        return MotionLinesModifier.ID;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(MotionLinesModifier.ID);
    }

    @Override
    public Icon getIcon()
    {
        return Icons.FORWARD;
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
        IKey own = MotionLinesLabels.param(paramId);
        IKey label = own == null ? MotionLabels.param(paramId) : own;

        return label == null ? IModifierClientDescriptor.super.getAnimatableParamLabel(paramId) : label;
    }

    @Override
    public IKey getDopeParamGroupLabel(String groupId)
    {
        IKey own = MotionLinesLabels.group(groupId);
        IKey label = own == null ? MotionLabels.group(groupId) : own;

        return label == null ? IModifierClientDescriptor.super.getDopeParamGroupLabel(groupId) : label;
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        return modifier instanceof MotionLinesModifier ? new UIMotionLinesModifierPanel() : null;
    }
}
