package mchorse.bbs_mod.modifiers.types.sound;

import mchorse.bbs_mod.film.variables.SoundLevels;
import mchorse.bbs_mod.modifiers.formula.FormulaModifierType;
import mchorse.bbs_mod.modifiers.formula.FormulaVariables;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
import java.util.List;

/** The scopes and the mask are the ones of the Math modifier: only where the value comes from is different. */
public class SoundModifierType extends FormulaModifierType
{
    public static final Link ID = Link.bbs("sound");

    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.";
    private static final List<String> DOPE_TRACKS = List.of("strength_x", "strength_y", "strength_z", "smoothing", "threshold", "envelope");
    private static final List<String> ANIMATABLE = List.of("strength_x", "strength_y", "strength_z", "smoothing", "threshold", "envelope", "enabled");
    private static final List<ExposedVariable> VARIABLES = createVariables();

    private static List<ExposedVariable> createVariables()
    {
        List<ExposedVariable> variables = new ArrayList<>();

        variables.add(createVariable("strength_x", "strength", 0D));
        variables.add(createVariable("strength_y", "strength", 0.5D));
        variables.add(createVariable("strength_z", "strength", 0D));
        variables.add(createVariable("smoothing", "smoothing", SoundLevels.SMOOTHING));
        variables.add(createVariable("threshold", "threshold", 0D));
        variables.addAll(FormulaVariables.ALL);

        return List.copyOf(variables);
    }

    private static ExposedVariable createVariable(String id, String tip, double value)
    {
        return ExposedVariable.instance(id, ValueType.FLOAT, value, PREFIX + "sound." + id, PREFIX + "tip.sound." + tip);
    }

    @Override
    public Link getId()
    {
        return ID;
    }

    @Override
    public Modifier create()
    {
        return new SoundModifier();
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
    public List<ExposedVariable> getExposedVariables()
    {
        return VARIABLES;
    }
}
