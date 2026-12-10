package mchorse.bbs_mod.modifiers.rope;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.DopeParamGroup;
import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
import java.util.List;

/** Type of {@link FishingLineModifier}: the rows of a rope and the ones of its bobbers. */
public class FishingLineModifierType extends RopeModifierType
{
    private static final List<ExposedVariable> VARIABLES = RopeVariables.ofFishingLine(new FishingLineModifier());
    private static final List<String> BOBBER_PARAMS = List.of(
        "bobber_origin", "bobber_destination", "bobber_size", "bobber_x", "bobber_y", "bobber_z", FishingLineModifier.BOBBER_TEXTURE
    );

    @Override
    public Link getId()
    {
        return FishingLineModifier.ID;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.GENERATE;
    }

    @Override
    public Modifier create()
    {
        return new FishingLineModifier();
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return VARIABLES;
    }

    @Override
    public List<String> getAnimatableParams()
    {
        List<String> params = new ArrayList<>(super.getAnimatableParams());

        params.addAll(BOBBER_PARAMS);

        return params;
    }

    @Override
    public List<String> getDopeTrackParams()
    {
        List<String> params = new ArrayList<>(super.getDopeTrackParams());

        params.addAll(BOBBER_PARAMS);

        return params;
    }

    @Override
    public List<DopeParamGroup> getDopeParamGroups()
    {
        List<DopeParamGroup> groups = new ArrayList<>(super.getDopeParamGroups());

        groups.add(new DopeParamGroup("bobber_offset", List.of("bobber_x", "bobber_y", "bobber_z")));

        return groups;
    }
}
