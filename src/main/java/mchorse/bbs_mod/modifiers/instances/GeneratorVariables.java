package mchorse.bbs_mod.modifiers.instances;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;

import java.util.List;

/**
 * The context variables every generator provides to the modifiers after it.
 * A generator type returns {@link #CONTEXT} (plus its own instance variables)
 * from {@code getExposedVariables()}.
 */
public final class GeneratorVariables
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.var.";

    public static final ExposedVariable INDEX = ExposedVariable.context(
        "index", ValueType.INT, PREFIX + "index", PREFIX + "index.description"
    );
    public static final ExposedVariable COUNT = ExposedVariable.context(
        "count", ValueType.INT, PREFIX + "count", PREFIX + "count.description"
    );
    public static final ExposedVariable T = ExposedVariable.context(
        "t", ValueType.FLOAT, PREFIX + "t", PREFIX + "t.description"
    );
    public static final ExposedVariable COPY_TIME = ExposedVariable.context(
        "copy.time", ValueType.FLOAT, PREFIX + "copy_time", PREFIX + "copy_time.description"
    );
    public static final ExposedVariable COPY_LIFE = ExposedVariable.context(
        "copy.life", ValueType.FLOAT, PREFIX + "copy_life", PREFIX + "copy_life.description"
    );
    public static final ExposedVariable OUTER_INDEX = ExposedVariable.context(
        "outer.index", ValueType.INT, PREFIX + "outer_index", PREFIX + "outer_index.description"
    );
    public static final ExposedVariable OUTER_COUNT = ExposedVariable.context(
        "outer.count", ValueType.INT, PREFIX + "outer_count", PREFIX + "outer_count.description"
    );
    public static final ExposedVariable OUTER_T = ExposedVariable.context(
        "outer.t", ValueType.FLOAT, PREFIX + "outer_t", PREFIX + "outer_t.description"
    );
    public static final ExposedVariable DEPTH = ExposedVariable.context(
        "depth", ValueType.INT, PREFIX + "depth", PREFIX + "depth.description"
    );

    public static final List<ExposedVariable> CONTEXT = List.of(
        INDEX, COUNT, T, COPY_TIME, COPY_LIFE, OUTER_INDEX, OUTER_COUNT, OUTER_T, DEPTH
    );

    private GeneratorVariables()
    {
    }
}
