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

public class OverlayPoseModifierType implements IModifierType
{
    public static final Link ID = Link.bbs("overlay_pose");

    private static final List<String> ANIMATABLE = List.of("envelope", "enabled");
    private static final List<String> DOPE_TRACKS = List.of("envelope");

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
        return new OverlayPoseModifier();
    }

    @Override
    public List<String> getAnimatableParams()
    {
        return ANIMATABLE;
    }

    @Override
    public List<String> getDopeTrackParams()
    {
        return DOPE_TRACKS;
    }

    @Override
    public boolean supportsEnvelope()
    {
        return true;
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return OverlayPoseVariables.ALL;
    }

    @Override
    public List<ExposedVariableFamily> getVariableFamilies()
    {
        return List.of(OverlayPoseVariables.LIMB);
    }

    @Override
    public List<ModifierScope> getSupportedScopes()
    {
        return List.of(ModifierScope.FORM, ModifierScope.LIMB);
    }

    /** An Overlay lives in the stack of a film replay or of an animation state. */
    @Override
    public boolean supportsStack(ModifierStackKind kind)
    {
        return kind.hostsOverlays();
    }

    @Override
    public boolean hasPoseTracks()
    {
        return true;
    }

    /** A form with no rig has no bones to move; a body part of it that has one can still be reached in the Limb scope. */
    @Override
    public ModifierCompatibility evaluateFormSupport(FormCapabilities form)
    {
        if (form != null && form.hasBoneRig)
        {
            return ModifierCompatibility.OK;
        }

        return new ModifierCompatibility(ModifierCompatibilityReason.TYPE_SPECIFIC, null);
    }

    @Override
    public boolean needsLimbsInLimbScope()
    {
        return true;
    }
}
