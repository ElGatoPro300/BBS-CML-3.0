package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
import java.util.List;

public class OverlayTransformModifierType implements IModifierType
{
    public static final Link ID = Link.bbs("overlay_transform");

    private static final List<String> DOPE_TRACKS = dopeTracks();
    private static final List<String> ANIMATABLE = animatable();

    private static List<String> dopeTracks()
    {
        List<String> tracks = new ArrayList<>(OverlayTransformChannels.ALL);

        /* Envelope last: a normal child track with its own interpolation, rarely edited */
        tracks.add("envelope");

        return List.copyOf(tracks);
    }

    private static List<String> animatable()
    {
        List<String> params = new ArrayList<>(DOPE_TRACKS);

        params.add("enabled");

        return List.copyOf(params);
    }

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
        return new OverlayTransformModifier();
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
        return OverlayTransformVariables.ALL;
    }

    /** The Limb scope reaches the base transforms of the forms and the body parts, never the bones of a model. */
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
}
