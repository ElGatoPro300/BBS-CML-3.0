package mchorse.bbs_mod.modifiers.particleeffects;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.DopeParamGroup;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerRole;
import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
import java.util.List;

/** Type of {@link ParticleEffectsModifier}. */
public class ParticleEffectsModifierType implements IModifierType
{
    private static final List<ExposedVariable> VARIABLES = ParticleEffectsVariables.of(new ParticleEffectsModifier());

    /** Every keyed row but the package one. */
    private static final List<String> DOPE_PARAMS = List.of(
        "mode", "particle", "arguments", "count", "frequency", "chance",
        "area_mode", "shape", "radius", "area_x", "area_y", "area_z", "offset_x", "offset_y", "offset_z",
        "velocity_x", "velocity_y", "velocity_z", "scatter", "seed", "envelope"
    );

    private static final List<DopeParamGroup> GROUPS = List.of(
        new DopeParamGroup("emission", List.of("mode", "count", "frequency", "chance")),
        new DopeParamGroup("particle", List.of("particle", "arguments")),
        new DopeParamGroup("area", List.of("area_mode", "shape", "radius", "area_x", "area_y", "area_z", "offset_x", "offset_y", "offset_z")),
        new DopeParamGroup("velocity", List.of("velocity_x", "velocity_y", "velocity_z", "scatter"))
    );

    @Override
    public Link getId()
    {
        return ParticleEffectsModifier.ID;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.GENERATE;
    }

    @Override
    public Modifier create()
    {
        return new ParticleEffectsModifier();
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return VARIABLES;
    }

    @Override
    public List<String> getAnimatableParams()
    {
        List<String> params = new ArrayList<>(DOPE_PARAMS);

        params.add("enabled");

        return params;
    }

    @Override
    public List<String> getDopeTrackParams()
    {
        return DOPE_PARAMS;
    }

    @Override
    public List<DopeParamGroup> getDopeParamGroups()
    {
        return GROUPS;
    }

    /** Fewer particles are given off as it fades, down to none. */
    @Override
    public boolean supportsEnvelope()
    {
        return true;
    }

    /** A real actor may give the same particles off itself, as it does with the swirls of a potion. */
    @Override
    public boolean supportsActorGate()
    {
        return true;
    }

    /** The particles are elements of their own: effects reach them by their layers. */
    @Override
    public RenderLayerRole getRenderLayerRole()
    {
        return RenderLayerRole.SOURCE;
    }
}
