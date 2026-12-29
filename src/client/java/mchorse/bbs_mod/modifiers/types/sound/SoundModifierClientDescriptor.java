package mchorse.bbs_mod.modifiers.types.sound;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableRegistry;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.types.formula.FormulaModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** Picker presentation of {@link SoundModifierType}. */
public class SoundModifierClientDescriptor extends FormulaModifierClientDescriptor
{
    public SoundModifierClientDescriptor()
    {
        super(SoundModifierType.ID, Icons.SOUND, 0x2f8f9d);
    }

    @Override
    public IKey getAnimatableParamLabel(String paramId)
    {
        ExposedVariable variable = ExposedVariableRegistry.INSTANCE.find(ModifierRegistry.INSTANCE.get(this.getTypeId()), paramId);

        return variable == null ? super.getAnimatableParamLabel(paramId) : L10n.lang(variable.nameKey());
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        return modifier instanceof SoundModifier ? new UISoundModifierPanel() : null;
    }
}
