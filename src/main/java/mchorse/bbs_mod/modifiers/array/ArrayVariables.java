package mchorse.bbs_mod.modifiers.array;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.instances.GeneratorVariables;
import mchorse.bbs_mod.modifiers.trail.CopyVariables;

import java.util.ArrayList;
import java.util.List;

/**
 * The variables an Array exposes: the generator context, the per-copy values every generator shares
 * ({@link CopyVariables}) and the basic parameters a rule may drive. "delay" is not repeated: it is the
 * shared instance variable (they share the id a rule writes to).
 */
public final class ArrayVariables
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.var.array.";

    public static final List<ExposedVariable> PARAMS = List.of(
        param("length", ValueType.FLOAT, 5D),
        param("relative_x", ValueType.FLOAT, 1D),
        param("relative_y", ValueType.FLOAT, 0D),
        param("relative_z", ValueType.FLOAT, 0D),
        param("constant_x", ValueType.FLOAT, 0D),
        param("constant_y", ValueType.FLOAT, 0D),
        param("constant_z", ValueType.FLOAT, 0D),
        param("min_opacity", ValueType.FLOAT, 1D),
        param("fade_in", ValueType.FLOAT, 0D),
        param("reverse_opacity", ValueType.BOOL, 0D),
        param("envelope", ValueType.FLOAT, 1D),
        param("enabled", ValueType.BOOL, 1D)
    );

    private ArrayVariables()
    {
    }

    /** Context variables of a generator followed by the Array's instance variables and parameters. */
    public static List<ExposedVariable> all()
    {
        List<ExposedVariable> all = new ArrayList<>(GeneratorVariables.CONTEXT);

        all.addAll(CopyVariables.SHARED);
        all.addAll(PARAMS);

        return all;
    }

    /** A parameter as a variable; its name is the label the panel and the tracks show. */
    private static ExposedVariable param(String id, ValueType type, double defaultValue)
    {
        return ExposedVariable.instance(
            id, type, defaultValue, "bbs.ui.forms.editors.modifiers.array." + id, PREFIX + "param.description"
        );
    }
}
