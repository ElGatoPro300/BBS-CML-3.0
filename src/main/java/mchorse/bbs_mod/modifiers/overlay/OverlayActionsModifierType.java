package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableFamily;
import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibilityReason;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.resources.Link;

import java.util.List;

/**
 * Overlay of the actions of a model form. The keyed track holds, per slot, the fields it overrides; a slot that is not there is
 * {@code <none>} and the layer below rules. Like the other Overlays it lives in the stack of a film replay or of an animation
 * state. It has no envelope: the values are steps (names, switches), so there is nothing to weigh.
 */
public class OverlayActionsModifierType implements IModifierType
{
    public static final Link ID = Link.bbs("overlay_actions");

    /** The id of the form type that has an {@code actions} property. */
    public static final String MODEL_FORM_TYPE_ID = "bbs:model";

    private static final List<String> ANIMATABLE = List.of("enabled");

    @Override
    public Link getId()
    {
        return ID;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.OVERLAY;
    }

    @Override
    public Modifier create()
    {
        return new OverlayActionsModifier();
    }

    /** The switch is the package row of the modifier; the track of the actions is not a float parameter. */
    @Override
    public List<String> getAnimatableParams()
    {
        return ANIMATABLE;
    }

    @Override
    public List<ExposedVariableFamily> getVariableFamilies()
    {
        return List.of(OverlayActionsVariables.SLOT);
    }

    /** The switch is the package row, not a child row; the track of the actions has its own sheet in the timeline phase. */
    @Override
    public List<String> getDopeTrackParams()
    {
        return List.of();
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return OverlayActionsVariables.ALL;
    }

    /** The actions belong to the form that owns the modifier: there is no Limb scope. */
    @Override
    public List<ModifierScope> getSupportedScopes()
    {
        return List.of(ModifierScope.FORM);
    }

    /** An Overlay lives in the stack of a film replay or of an animation state. */
    @Override
    public boolean supportsStack(ModifierStackKind kind)
    {
        return kind.hostsOverlays();
    }

    /** Only a model form has actions; on another form the modifier is added and says it has nothing to drive. */
    @Override
    public ModifierCompatibility evaluateFormSupport(FormCapabilities form)
    {
        if (form != null && MODEL_FORM_TYPE_ID.equals(form.formTypeId))
        {
            return ModifierCompatibility.OK;
        }

        return new ModifierCompatibility(ModifierCompatibilityReason.TYPE_SPECIFIC, null);
    }
}
