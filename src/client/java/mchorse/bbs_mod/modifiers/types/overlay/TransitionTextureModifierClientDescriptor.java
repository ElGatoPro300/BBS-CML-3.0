package mchorse.bbs_mod.modifiers.types.overlay;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overlay.TransitionTextureModifier;
import mchorse.bbs_mod.modifiers.overlay.TransitionTextureModifierType;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/**
 * Picker presentation for {@link TransitionTextureModifierType}.
 */
public class TransitionTextureModifierClientDescriptor extends OverlayTextureModifierClientDescriptor
{
    @Override
    public Link getTypeId()
    {
        return TransitionTextureModifierType.ID;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(TransitionTextureModifierType.ID);
    }

    @Override
    public Icon getIcon()
    {
        return Icons.FADING;
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        return modifier instanceof TransitionTextureModifier ? new UITransitionTextureModifierPanel() : null;
    }

    @Override
    public IKey getAnimatableParamLabel(String paramId)
    {
        switch (paramId)
        {
            case "mode":
            case "reverse":
            case "block_size":
            case "flash":
            case "flash_r":
            case "flash_g":
            case "flash_b":
            case "pbr_glow":
            case "pbr_glow_strength":
            case "pbr_format":
            case "replace":
            case "origin_x":
            case "origin_y":
            case "origin_z":
            case "edge_hardness":
            case "wave_shape":
            case "wave_texture":
            case "wave_depth":
            case "wave_rotation":
            case "wave_width":
            case "wave_height":
            case "flash_hardness":
            case "flash_width":
            case "pose_snapshot":
            case "origin_source":
            case "origin_replay":
                return UIKeys.FORMS_EDITORS_MODIFIERS_TRANSITION_TEXTURE.get(paramId);
            default:
                return super.getAnimatableParamLabel(paramId);
        }
    }

    @Override
    public IKey getDopeParamGroupLabel(String groupId)
    {
        return UIKeys.FORMS_EDITORS_MODIFIERS_TRANSITION_TEXTURE.get(groupId);
    }
}
