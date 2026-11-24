package mchorse.bbs_mod.modifiers.types.formula;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.formula.FormulaModifier;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;

/**
 * Picker presentation of the Math and Replace types: they differ only in their id, icon and accent, and share the panel of the
 * formula.
 */
public class FormulaModifierClientDescriptor implements IModifierClientDescriptor
{
    private final Link typeId;
    private final Icon icon;
    private final int color;

    public FormulaModifierClientDescriptor(Link typeId, Icon icon, int color)
    {
        this.typeId = typeId;
        this.icon = icon;
        this.color = color;
    }

    @Override
    public Link getTypeId()
    {
        return this.typeId;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(this.typeId);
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
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        return modifier instanceof FormulaModifier ? new UIFormulaModifierPanel() : null;
    }
}
