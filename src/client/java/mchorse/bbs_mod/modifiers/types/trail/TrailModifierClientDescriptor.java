package mchorse.bbs_mod.modifiers.types.trail;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibilityReason;
import mchorse.bbs_mod.modifiers.trail.TrailModifier;
import mchorse.bbs_mod.modifiers.trail.TrailModifierType;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/**
 * Picker presentation for {@link TrailModifierType}.
 */
public class TrailModifierClientDescriptor implements IModifierClientDescriptor
{
    public static final int MENU_COLOR = 0x2f9fd8;

    @Override
    public Link getTypeId()
    {
        return TrailModifierType.ID;
    }

    @Override
    public IKey getDisplayName()
    {
        return UIKeys.C_MODIFIER_TYPE.get(TrailModifierType.ID);
    }

    @Override
    public Icon getIcon()
    {
        return Icons.COPY;
    }

    @Override
    public int getMenuAccentColor()
    {
        return MENU_COLOR;
    }

    @Override
    public IKey getIncompatibilityTooltip(ModifierCompatibility compatibility)
    {
        return compatibility.reason == ModifierCompatibilityReason.INCOMPATIBLE_FORM_TYPE ? UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_INCOMPATIBLE_PARTICLE : null;
    }

    @Override
    public IKey getAnimatableParamLabel(String paramId)
    {
        switch (paramId)
        {
            case "delay":
                return UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_DELAY;
            case "min_opacity":
                return UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_MIN_OPACITY;
            case "freeze":
                return UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_FREEZE;
            case "freeze_interval":
                return UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_FREEZE_INTERVAL;
            case "fade_in":
                return UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_FADE_IN;
            case "reverse_opacity":
                return UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_REVERSE_OPACITY;
            case "distance":
                return UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_DISTANCE;
            case "transition":
                return UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_TRANSITION;
            case "enabled_transition":
                return UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_ENABLED_TRANSITION;
            case "min_distance":
                return UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_MIN_DISTANCE;
            case "distance_fade":
                return UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_DISTANCE_FADE;
            case "time_density":
                return UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_TIME_DENSITY;
            default:
                return IModifierClientDescriptor.super.getAnimatableParamLabel(paramId);
        }
    }

    @Override
    public UIModifierPanel createEditorPanel(Modifier modifier)
    {
        return modifier instanceof TrailModifier ? new UITrailModifierPanel() : null;
    }
}
