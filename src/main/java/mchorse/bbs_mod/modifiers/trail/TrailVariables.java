package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.instances.GeneratorVariables;

import java.util.ArrayList;
import java.util.List;

/**
 * The variables a Trail exposes: the generator context plus the per-copy values
 * a rule may override. Their defaults are what the basic parameters produce for
 * each copy. Localization keys live under {@code bbs.ui.forms.editors.modifiers.var.trail.*}
 * (strings arrive with the modifier's panel).
 */
public final class TrailVariables
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.var.trail.";

    public static final ExposedVariable OPACITY = instance("opacity", ValueType.FLOAT, 1D);
    /** Ticks this copy lags behind (follow) or the age of its snapshot (freeze). */
    public static final ExposedVariable DELAY = instance("delay", ValueType.FLOAT, 0D);
    public static final ExposedVariable SHADOW = instance("shadow", ValueType.BOOL, 0D);
    public static final ExposedVariable ANCHOR = ExposedVariable.instanceEnum(
        "anchor", TrailAnchor.OPTIONS, 0, PREFIX + "anchor", PREFIX + "anchor.description"
    );
    public static final ExposedVariable OFFSET_X = instance("offset_x", ValueType.FLOAT, 0D);
    public static final ExposedVariable OFFSET_Y = instance("offset_y", ValueType.FLOAT, 0D);
    public static final ExposedVariable OFFSET_Z = instance("offset_z", ValueType.FLOAT, 0D);
    public static final ExposedVariable SCALE_X = instance("scale_x", ValueType.FLOAT, 1D);
    public static final ExposedVariable SCALE_Y = instance("scale_y", ValueType.FLOAT, 1D);
    public static final ExposedVariable SCALE_Z = instance("scale_z", ValueType.FLOAT, 1D);

    public static final List<ExposedVariable> INSTANCE = List.of(
        OPACITY, DELAY, SHADOW, ANCHOR, OFFSET_X, OFFSET_Y, OFFSET_Z, SCALE_X, SCALE_Y, SCALE_Z
    );

    private TrailVariables()
    {
    }

    /** Context variables of a generator followed by the Trail's instance variables. */
    public static List<ExposedVariable> all()
    {
        List<ExposedVariable> all = new ArrayList<>(GeneratorVariables.CONTEXT);

        all.addAll(INSTANCE);

        return all;
    }

    private static ExposedVariable instance(String id, ValueType type, double defaultValue)
    {
        return ExposedVariable.instance(id, type, defaultValue, PREFIX + id, PREFIX + id + ".description");
    }
}
