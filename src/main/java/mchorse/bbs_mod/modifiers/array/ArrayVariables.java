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

    /* "count" is not listed: the context variable of every generator already has that id (the number of instances), and the key of the count is read through it */
    private static final String NAMES = "bbs.ui.forms.editors.modifiers.array.";

    public static final List<ExposedVariable> PARAMS = List.of(
        ExposedVariable.instanceEnum("fit_type", ArrayFitType.OPTIONS, 0, NAMES + "fit_type", PREFIX + "param.description"),
        param("length", ValueType.FLOAT, 5D, "array.length"),
        param("relative_x", ValueType.FLOAT, 1D, "array.relative_x"),
        param("relative_y", ValueType.FLOAT, 0D, "array.relative_y"),
        param("relative_z", ValueType.FLOAT, 0D, "array.relative_z"),
        param("constant_x", ValueType.FLOAT, 0D, "array.constant_x"),
        param("constant_y", ValueType.FLOAT, 0D, "array.constant_y"),
        param("constant_z", ValueType.FLOAT, 0D, "array.constant_z"),
        ExposedVariable.instanceEnum("offset_space", ArraySpace.OPTIONS, 0, NAMES + "space", PREFIX + "param.description"),
        ExposedVariable.instanceEnum("object_mode", ArrayObjectMode.OPTIONS, 0, NAMES + "object_mode", PREFIX + "param.description"),
        param("delay_position", ValueType.BOOL, 0D, "array.delay_position"),
        param("later_use_copy_time", ValueType.BOOL, 0D, "trail.later_copy_time"),
        param("shadows", ValueType.BOOL, 0D, "trail.shadows"),
        param("propagate", ValueType.BOOL, 1D, "trail.propagate"),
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
