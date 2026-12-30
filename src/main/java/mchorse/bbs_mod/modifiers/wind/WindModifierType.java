package mchorse.bbs_mod.modifiers.wind;

import mchorse.bbs_mod.modifiers.geometry.GeometryTable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.motion.MotionModifierType;
import mchorse.bbs_mod.resources.Link;

import java.util.List;
import java.util.Objects;

/** Type of {@link WindModifier}. */
public class WindModifierType extends MotionModifierType
{
    private static final List<String> DOPE_PARAMS = List.of("strength", "direction", "speed", "gusts", "height", "envelope");

    public WindModifierType()
    {
        /* The table is registered when its class is first used: later than the first walk, that one would not collect it */
        Objects.requireNonNull(GeometryTable.CAPABILITY);
    }

    @Override
    public Link getId()
    {
        return WindModifier.ID;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.DEFORM;
    }

    @Override
    public Modifier create()
    {
        return new WindModifier();
    }

    @Override
    public List<String> getDopeTrackParams()
    {
        return DOPE_PARAMS;
    }

    @Override
    public boolean showsDopeParam(Modifier modifier, String paramId)
    {
        return true;
    }

    @Override
    public String dopeLayoutKey(Modifier modifier)
    {
        return "";
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return WindVariables.ALL;
    }
}
