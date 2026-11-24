package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableFamily;

import java.util.List;

/**
 * The per-copy variables every generator of copies exposes: opacity, delay, shadow, the transform of the whole
 * copy and the per-limb family. A rule may override them on any generator. Localization keys live under
 * {@code bbs.ui.forms.editors.modifiers.var.trail.*}; their texts speak of "this copy" and fit every generator.
 */
public final class CopyVariables
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.var.trail.";

    public static final ExposedVariable OPACITY = instance("opacity", ValueType.FLOAT, 1D);
    /** Ticks this copy lags behind (follow) or the age of its snapshot (freeze). */
    public static final ExposedVariable DELAY = instance("delay", ValueType.FLOAT, 0D);
    public static final ExposedVariable SHADOW = instance("shadow", ValueType.BOOL, 0D);
    /*
     * Transform of the whole copy, as var.transform.<kind>_<axis>. Translation
     * moves the copy in the world (entity space), pivot is the local point the
     * rotation (degrees, X then Y then Z) and the scale turn and grow around.
     */
    public static final ExposedVariable TRANSLATE_X = instance("transform.translate_x", ValueType.FLOAT, 0D);
    public static final ExposedVariable TRANSLATE_Y = instance("transform.translate_y", ValueType.FLOAT, 0D);
    public static final ExposedVariable TRANSLATE_Z = instance("transform.translate_z", ValueType.FLOAT, 0D);
    public static final ExposedVariable ROTATE_X = instance("transform.rotate_x", ValueType.FLOAT, 0D);
    public static final ExposedVariable ROTATE_Y = instance("transform.rotate_y", ValueType.FLOAT, 0D);
    public static final ExposedVariable ROTATE_Z = instance("transform.rotate_z", ValueType.FLOAT, 0D);
    public static final ExposedVariable SCALE_X = instance("transform.scale_x", ValueType.FLOAT, 1D);
    public static final ExposedVariable SCALE_Y = instance("transform.scale_y", ValueType.FLOAT, 1D);
    public static final ExposedVariable SCALE_Z = instance("transform.scale_z", ValueType.FLOAT, 1D);
    public static final ExposedVariable PIVOT_X = instance("transform.pivot_x", ValueType.FLOAT, 0D);
    public static final ExposedVariable PIVOT_Y = instance("transform.pivot_y", ValueType.FLOAT, 0D);
    public static final ExposedVariable PIVOT_Z = instance("transform.pivot_z", ValueType.FLOAT, 0D);

    /** The instance variables shared by every generator, in the order the catalog lists them. */
    public static final List<ExposedVariable> SHARED = List.of(
        OPACITY, DELAY, SHADOW,
        TRANSLATE_X, TRANSLATE_Y, TRANSLATE_Z, ROTATE_X, ROTATE_Y, ROTATE_Z,
        SCALE_X, SCALE_Y, SCALE_Z, PIVOT_X, PIVOT_Y, PIVOT_Z
    );

    /** Per-limb transform of a copy: {@code limb.<bone>.transform.<kind>_<axis>} (pivot is only for the whole copy). */
    public static final ExposedVariableFamily LIMB = new ExposedVariableFamily(
        "limb",
        List.of(TRANSLATE_X, TRANSLATE_Y, TRANSLATE_Z, ROTATE_X, ROTATE_Y, ROTATE_Z, SCALE_X, SCALE_Y, SCALE_Z),
        "bbs.ui.forms.editors.modifiers.variables.limb_title",
        "bbs.ui.forms.editors.modifiers.variables.limb_name",
        "bbs.ui.forms.editors.modifiers.variables.limb_description"
    );

    private CopyVariables()
    {
    }

    private static ExposedVariable instance(String id, ValueType type, double defaultValue)
    {
        return ExposedVariable.instance(id, type, defaultValue, PREFIX + id, PREFIX + id + ".description");
    }
}
