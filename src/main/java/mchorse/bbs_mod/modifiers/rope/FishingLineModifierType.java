package mchorse.bbs_mod.modifiers.rope;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.DopeParamGroup;
import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
import java.util.List;

/** Type of {@link FishingLineModifier}: the rows of a rope and the ones of its bobbers and particles. */
public class FishingLineModifierType extends RopeModifierType
{
    private static final List<ExposedVariable> VARIABLES = RopeVariables.ofFishingLine(new FishingLineModifier());
    private static final List<String> EXTRA_PARAMS = List.of(
        "cast_rod", "bobber_origin", "bobber_destination", "bobber_size", "bobber_x", "bobber_y", "bobber_z", FishingLineModifier.BOBBER_TEXTURE,
        "bobber_dip", "particle_state", "particle_seed", "splash_chance", "splash_near", "splash_far",
        "wake_random", "wake_direction", "wake_distance", "wake_wiggle", "bite_sound",
        "waiting_particle", "waiting_arguments", "waiting_secondary", "waiting_secondary_arguments",
        "approaching_particle", "approaching_arguments", "approaching_secondary", "approaching_secondary_arguments",
        "bite_particle", "bite_arguments", "bite_secondary", "bite_secondary_arguments",
        "life_mode", "life_blocks", "pop_particle", "pop_arguments",
        "entry_particle", "entry_arguments", "entry_secondary", "entry_secondary_arguments",
        "entry_sound", "cast_sound", "reel_sound"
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

        params.addAll(EXTRA_PARAMS);

        return params;
    }

    @Override
    public List<String> getDopeTrackParams()
    {
        List<String> params = new ArrayList<>(super.getDopeTrackParams());

        params.addAll(EXTRA_PARAMS);

        return params;
    }

    @Override
    public List<DopeParamGroup> getDopeParamGroups()
    {
        List<DopeParamGroup> groups = new ArrayList<>(super.getDopeParamGroups());

        groups.add(new DopeParamGroup("bobbers",
            List.of("cast_rod", "bobber_destination", "bobber_origin", "bobber_size", "bobber_x", "bobber_y", "bobber_z", "bobber_dip", FishingLineModifier.BOBBER_TEXTURE)));
        groups.add(new DopeParamGroup("entry_particles",
            List.of("cast_sound", "reel_sound", "entry_particle", "entry_arguments", "entry_secondary", "entry_secondary_arguments", "entry_sound")));
        groups.add(new DopeParamGroup("habitat", List.of("life_mode", "life_blocks", "pop_particle", "pop_arguments")));
        groups.add(new DopeParamGroup("waiting_particles",
            List.of("waiting_particle", "waiting_arguments", "waiting_secondary", "waiting_secondary_arguments", "splash_chance", "splash_near", "splash_far")));
        groups.add(new DopeParamGroup("approaching_particles", List.of("approaching_particle", "approaching_arguments", "approaching_secondary",
            "approaching_secondary_arguments", "wake_random", "wake_direction", "wake_distance", "wake_wiggle")));
        groups.add(new DopeParamGroup("bite_particles",
            List.of("bite_particle", "bite_arguments", "bite_secondary", "bite_secondary_arguments", "bite_sound")));

        return groups;
    }
}
