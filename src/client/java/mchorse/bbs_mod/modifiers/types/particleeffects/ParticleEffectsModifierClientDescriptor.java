package mchorse.bbs_mod.modifiers.types.particleeffects;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsModifier;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** How the Particle effects modifier is shown: its name, icon, panel and the names of its tracks. */
public class ParticleEffectsModifierClientDescriptor implements IModifierClientDescriptor
{
    @Override
    public Link getTypeId()
    {
        return ParticleEffectsModifier.ID;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(ParticleEffectsModifier.ID);
    }

    @Override
    public Icon getIcon()
    {
        return Icons.PARTICLE;
    }

    @Override
    public int getMenuAccentColor()
    {
        return 0x9b6fc4;
    }

    @Override
    public IKey getIncompatibilityTooltip(ModifierCompatibility compatibility)
    {
        return null;
    }

    @Override
    public IKey getAnimatableParamLabel(String paramId)
    {
        IKey label = ParticleEffectsLabels.param(paramId);

        return label == null ? IModifierClientDescriptor.super.getAnimatableParamLabel(paramId) : label;
    }

    @Override
    public IKey getDopeParamGroupLabel(String groupId)
    {
        IKey label = ParticleEffectsLabels.group(groupId);

        return label == null ? IModifierClientDescriptor.super.getDopeParamGroupLabel(groupId) : label;
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        return modifier instanceof ParticleEffectsModifier ? new UIParticleEffectsModifierPanel() : null;
    }
}
