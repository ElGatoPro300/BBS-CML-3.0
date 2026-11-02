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
        param("length", ValueType.FLOAT, 5D, "array.length"),
        param("relative_x", ValueType.FLOAT, 1D, "array.relative_x"),
        param("relative_y", ValueType.FLOAT, 0D, "array.relative_y"),
        param("relative_z", ValueType.FLOAT, 0D, "array.relative_z"),
        param("constant_x", ValueType.FLOAT, 0D, "array.constant_x"),
        param("constant_y", ValueType.FLOAT, 0D, "array.constant_y"),
        param("constant_z", ValueType.FLOAT, 0D, "array.constant_z"),
        param("min_opacity", ValueType.FLOAT, 1D, "trail.min_opacity"),
        param("fade_in", ValueType.FLOAT, 0D, "trail.fade_in"),
        param("reverse_opacity", ValueType.BOOL, 0D, "trail.reverse_opacity"),
        param("envelope", ValueType.FLOAT, 1D, "envelope"),
        param("enabled", ValueType.BOOL, 1D, "enabled")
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
    private static ExposedVariable param(String id, ValueType type, double defaultValue, String label)
    {
        return ExposedVariable.instance(
            id, type, defaultValue, "bbs.ui.forms.editors.modifiers." + label, PREFIX + "param.description"
        );
    }
}
