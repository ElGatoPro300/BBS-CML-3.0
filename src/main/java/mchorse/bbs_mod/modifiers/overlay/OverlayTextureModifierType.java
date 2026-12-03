package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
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

public class OverlayTextureModifierType implements IModifierType
{
    public static final Link ID = Link.bbs("overlay_texture");

    private static final List<String> ANIMATABLE = List.of("envelope", "hide_below", "enabled");
    private static final List<String> DOPE_TRACKS = List.of("envelope", "hide_below");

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
        return new OverlayTextureModifier();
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
        return OverlayTextureVariables.ALL;
    }

    /** The Limb scope ticks forms and body parts; a bone has no texture of its own. */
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
    public boolean hasTextureTracks()
    {
        return true;
    }

    /** A form with no texture shows nothing of it; a body part of it that has one still does. */
    @Override
    public ModifierCompatibility evaluateFormSupport(FormCapabilities form)
    {
        if (form == null || form.hasTexture)
        {
            return ModifierCompatibility.OK;
        }

        return new ModifierCompatibility(ModifierCompatibilityReason.TYPE_SPECIFIC, null);
    }

    @Override
    public boolean reachesBodyPartsInFormScope(Modifier modifier)
    {
        return true;
    }
}
