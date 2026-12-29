package mchorse.bbs_mod.modifiers.motionlines;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableFamily;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.motion.MotionModifierType;
import mchorse.bbs_mod.modifiers.motion.MotionTracks;
import mchorse.bbs_mod.modifiers.registry.DopeParamGroup;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerRole;
import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Type of {@link MotionLinesModifier}. */
public class MotionLinesModifierType extends MotionModifierType
{
    private static final List<String> DOPE_PARAMS = List.of(
        "count", "length", "max_length", "length_random", "seed", "width", "taper", "spread_x", "spread_y", "spread_z", "gap",
        "start_color_r", "start_color_g", "start_color_b", "start_color_a", "end_color_r", "end_color_g", "end_color_b", "end_color_a",
        MotionTracks.WINDOW, "min_speed", "speed_fade", "min_turn", "turn_fade", "manual_x", "manual_y", "manual_z", "envelope"
    );

    private static final List<DopeParamGroup> GROUPS = groups();

    private static List<DopeParamGroup> groups()
    {
        List<DopeParamGroup> groups = new ArrayList<>();

        groups.add(new DopeParamGroup("shape", List.of("width", "taper", "spread_x", "spread_y", "spread_z", "gap")));
        groups.add(new DopeParamGroup("start_color", List.of("start_color_r", "start_color_g", "start_color_b", "start_color_a")));
        groups.add(new DopeParamGroup("end_color", List.of("end_color_r", "end_color_g", "end_color_b", "end_color_a")));
        groups.addAll(MotionTracks.GROUPS);

        return List.copyOf(groups);
    }

    public MotionLinesModifierType()
    {
        /* The table is registered when its class is first used: later than the first walk, that one would not collect it */
        Objects.requireNonNull(MotionLinesTable.CAPABILITY);
    }

    @Override
    public Link getId()
    {
        return MotionLinesModifier.ID;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.GENERATE;
    }

    @Override
    public Modifier create()
    {
        return new MotionLinesModifier();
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

    /** The lines are elements of their own: other effects reach them by their layers. */
    @Override
    public RenderLayerRole getRenderLayerRole()
    {
        return RenderLayerRole.SOURCE;
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return MotionLinesVariables.ALL;
    }

    @Override
    public List<ExposedVariableFamily> getVariableFamilies()
    {
        return List.of(MotionLinesVariables.LIMB);
    }
}
