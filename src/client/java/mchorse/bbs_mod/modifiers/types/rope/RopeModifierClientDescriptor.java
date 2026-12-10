package mchorse.bbs_mod.modifiers.types.rope;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.rope.FishingLineModifier;
import mchorse.bbs_mod.modifiers.rope.RopeModifier;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;

/** How a rope modifier type is shown: its name, icon, panel and the names of its tracks. */
public class RopeModifierClientDescriptor implements IModifierClientDescriptor
{
    private final Link type;
    private final Icon icon;
    private final int color;

    public RopeModifierClientDescriptor(Link type, Icon icon, int color)
    {
        this.type = type;
        this.icon = icon;
        this.color = color;
    }

    @Override
    public Link getTypeId()
    {
        return this.type;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(this.type);
    }

    @Override
    public Icon getIcon()
    {
        return this.icon;
    }

    @Override
    public int getMenuAccentColor()
    {
        return this.color;
    }

    @Override
    public IKey getIncompatibilityTooltip(ModifierCompatibility compatibility)
    {
        return null;
    }

    @Override
    public IKey getAnimatableParamLabel(String paramId)
    {
        IKey label = RopeLabels.param(paramId);

        return label == null ? IModifierClientDescriptor.super.getAnimatableParamLabel(paramId) : label;
    }

    @Override
    public IKey getDopeParamGroupLabel(String groupId)
    {
        IKey label = RopeLabels.group(groupId);

        return label == null ? IModifierClientDescriptor.super.getDopeParamGroupLabel(groupId) : label;
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        if (modifier instanceof FishingLineModifier)
        {
            return new UIFishingLineModifierPanel();
        }

        return modifier instanceof RopeModifier ? new UIRopeModifierPanel() : null;
    }
}
