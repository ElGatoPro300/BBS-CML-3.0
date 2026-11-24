package mchorse.bbs_mod.modifiers.types.step;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.step.StepModifier;
import mchorse.bbs_mod.modifiers.step.StepModifierType;
import mchorse.bbs_mod.modifiers.step.StepVariables;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** Picker presentation of {@link StepModifierType}; its inspector is {@link UIStepModifierPanel}. */
public class StepModifierClientDescriptor implements IModifierClientDescriptor
{
    public static final int MENU_COLOR = 0x4fb8b0;

    @Override
    public Link getTypeId()
    {
        return StepModifierType.ID;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(StepModifierType.ID);
    }

    @Override
    public Icon getIcon()
    {
        return Icons.INTERP_STEP;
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
        if ("enabled".equals(paramId))
        {
            return IModifierClientDescriptor.super.getAnimatableParamLabel(paramId);
        }

        return L10n.lang(StepVariables.PREFIX + paramId);
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        return modifier instanceof StepModifier ? new UIStepModifierPanel() : null;
    }
}
