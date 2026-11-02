package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableFamily;
import mchorse.bbs_mod.modifiers.instances.GeneratorVariables;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The variables a Trail exposes: the generator context plus the per-copy values
 * a rule may override. Their defaults are what the basic parameters produce for
 * each copy. Localization keys live under {@code bbs.ui.forms.editors.modifiers.var.trail.*}
 * (strings arrive with the modifier's panel).
 */
public final class TrailVariables
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.var.trail.";

    public static final ExposedVariable OPACITY = CopyVariables.OPACITY;
    public static final ExposedVariable DELAY = CopyVariables.DELAY;
    public static final ExposedVariable SHADOW = CopyVariables.SHADOW;
    public static final ExposedVariable TRANSLATE_X = CopyVariables.TRANSLATE_X;
    public static final ExposedVariable TRANSLATE_Y = CopyVariables.TRANSLATE_Y;
    public static final ExposedVariable TRANSLATE_Z = CopyVariables.TRANSLATE_Z;
    public static final ExposedVariable ROTATE_X = CopyVariables.ROTATE_X;
    public static final ExposedVariable ROTATE_Y = CopyVariables.ROTATE_Y;
    public static final ExposedVariable ROTATE_Z = CopyVariables.ROTATE_Z;
    public static final ExposedVariable SCALE_X = CopyVariables.SCALE_X;
    public static final ExposedVariable SCALE_Y = CopyVariables.SCALE_Y;
    public static final ExposedVariable SCALE_Z = CopyVariables.SCALE_Z;
    public static final ExposedVariable PIVOT_X = CopyVariables.PIVOT_X;
    public static final ExposedVariable PIVOT_Y = CopyVariables.PIVOT_Y;
    public static final ExposedVariable PIVOT_Z = CopyVariables.PIVOT_Z;
    public static final ExposedVariable ANCHOR = ExposedVariable.instanceEnum(
        "anchor", TrailAnchor.OPTIONS, 0, PREFIX + "anchor", PREFIX + "anchor.description"
    );
    /** What a frozen copy keeps of its instant: everything (a photograph) or only its position. */
    public static final ExposedVariable FREEZE_MODE = ExposedVariable.instanceEnum(
        "freeze_mode", TrailFreezeMode.OPTIONS, 0, PREFIX + "freeze_mode", PREFIX + "freeze_mode.description"
    );
    /* Minimum travel before this copy shows (see TrailThreshold). */
    public static final ExposedVariable MIN_DISTANCE = instance("threshold.min_distance", ValueType.FLOAT, 0D);
    public static final ExposedVariable FADE_DISTANCE = instance("threshold.fade_distance", ValueType.FLOAT, TrailThreshold.DEFAULT_FADE);
    public static final ExposedVariable HIDE_WHEN_STILL = instance("threshold.hide_when_still", ValueType.BOOL, 1D);

    /*
     * The basic parameters of the Trail, the values its panel and its tracks edit, with the defaults of a new
     * one. "delay" is not repeated: it is the instance variable above (they share the id a rule writes to).
     */
    public static final List<ExposedVariable> PARAMS = List.of(
        param("min_opacity", ValueType.FLOAT, 0.1D, "trail.min_opacity"),
        param("freeze", ValueType.BOOL, 0D, "trail.freeze"),
        param("freeze_interval", ValueType.FLOAT, 10D, "trail.freeze_interval"),
        param("fade_in", ValueType.FLOAT, 4D, "trail.fade_in"),
        param("reverse_opacity", ValueType.BOOL, 0D, "trail.reverse_opacity"),
        param("distance", ValueType.FLOAT, 1D, "trail.distance"),
        param("time_density", ValueType.FLOAT, 1D, "trail.time_density"),
        param("min_distance", ValueType.FLOAT, 0D, "trail.min_distance"),
        param("distance_fade", ValueType.FLOAT, TrailThreshold.DEFAULT_FADE, "trail.distance_fade"),
        param("transition", ValueType.FLOAT, 0D, "trail.transition"),
        param("enabled_transition", ValueType.FLOAT, 0D, "trail.enabled_transition"),
        param("envelope", ValueType.FLOAT, 1D, "envelope"),
        param("enabled", ValueType.BOOL, 1D, "enabled")
    );

    public static final List<ExposedVariable> INSTANCE = List.of(
        OPACITY, DELAY, SHADOW, ANCHOR, FREEZE_MODE, MIN_DISTANCE, FADE_DISTANCE, HIDE_WHEN_STILL,
        TRANSLATE_X, TRANSLATE_Y, TRANSLATE_Z, ROTATE_X, ROTATE_Y, ROTATE_Z,
        SCALE_X, SCALE_Y, SCALE_Z, PIVOT_X, PIVOT_Y, PIVOT_Z
    );

    public static final ExposedVariableFamily LIMB = CopyVariables.LIMB;

    /** Ids used before the transform variables were grouped, and what they became. */
    private static final Map<String, String> RENAMED = Map.of(
        "offset_x", "transform.translate_x",
        "offset_y", "transform.translate_y",
        "offset_z", "transform.translate_z",
        "scale_x", "transform.scale_x",
        "scale_y", "transform.scale_y",
        "scale_z", "transform.scale_z"
    );

    private TrailVariables()
    {
    }

    /** Localization key of the name of a whole-copy transform channel, reused for the per-limb ones. */
    public static String channelNameKey(int kindIndex, int axisIndex)
    {
        return PREFIX + "transform." + TrailLimbVariable.KINDS.get(kindIndex) + "_" + TrailLimbVariable.AXES.get(axisIndex);
    }

    /** The current id of a variable that may have been saved under an older one. */
    public static String migrate(String id)
    {
        return RENAMED.getOrDefault(id, id);
    }

    /** Context variables of a generator followed by the Trail's instance variables. */
    public static List<ExposedVariable> all()
    {
        List<ExposedVariable> all = new ArrayList<>(GeneratorVariables.CONTEXT);

        all.addAll(INSTANCE);
        all.addAll(PARAMS);

        return all;
    }

    /** A parameter as a variable; its name is the label the panel and the tracks already show. */
    private static ExposedVariable param(String id, ValueType type, double defaultValue, String label)
    {
        return ExposedVariable.instance(
            id, type, defaultValue, "bbs.ui.forms.editors.modifiers." + label, PREFIX + "param.description"
        );
    }

    private static ExposedVariable instance(String id, ValueType type, double defaultValue)
    {
        return ExposedVariable.instance(id, type, defaultValue, PREFIX + id, PREFIX + id + ".description");
    }
}
