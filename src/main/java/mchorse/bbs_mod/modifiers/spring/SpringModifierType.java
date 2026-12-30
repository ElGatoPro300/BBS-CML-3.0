package mchorse.bbs_mod.modifiers.spring;

import mchorse.bbs_mod.modifiers.geometry.GeometryTable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.motion.MotionModifierType;
import mchorse.bbs_mod.modifiers.registry.DopeParamGroup;
import mchorse.bbs_mod.resources.Link;

import java.util.List;
import java.util.Objects;

/** Type of {@link SpringModifier}. */
public class SpringModifierType extends MotionModifierType
{
    private static final List<String> DOPE_PARAMS = List.of(
        "speed", "bounce", "position_x", "position_y", "position_z", "turn", "size", "max_distance", "chain_delay", "envelope"
    );
    private static final List<DopeParamGroup> GROUPS = List.of(new DopeParamGroup("position", List.of("position_x", "position_y", "position_z")));

    public SpringModifierType()
    {
        /* The table is registered when its class is first used: later than the first walk, that one would not collect it */
        Objects.requireNonNull(GeometryTable.CAPABILITY);
    }

    @Override
    public Link getId()
    {
        return SpringModifier.ID;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.DEFORM;
    }

    @Override
    public Modifier create()
    {
        return new SpringModifier();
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

    /** The delay along a chain is of the bones that go by themselves. */
    @Override
    public boolean showsDopeParam(Modifier modifier, String paramId)
    {
        return !paramId.equals("chain_delay") || modifier instanceof SpringModifier spring && spring.separateBones.get();
    }

    @Override
    public String dopeLayoutKey(Modifier modifier)
    {
        return String.valueOf(this.showsDopeParam(modifier, "chain_delay"));
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return SpringVariables.ALL;
    }
}
