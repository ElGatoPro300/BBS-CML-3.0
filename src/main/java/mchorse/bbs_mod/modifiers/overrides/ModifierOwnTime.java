package mchorse.bbs_mod.modifiers.overrides;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;

/**
 * The tick a modifier reads its own keys at (its tracks and keyed parameters), as a Variables rule can set it. The walk chooses a
 * default tick for each modifier (the Trail shift, then the Step); a rule on the universal {@code time} variable of the modifier
 * replaces or shifts that tick. It does not move the pose, the properties or the animation of the form, which belong to the Step
 * and to the Trail. Zero-UI.
 */
public final class ModifierOwnTime
{
    /** Id of the universal instance variable every type that {@code readsOwnTime} exposes. */
    public static final String ID = "time";

    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.var.";

    /** The default of the descriptor is only a placeholder: the real default is the tick the walk chose for the modifier. */
    public static final ExposedVariable VARIABLE = ExposedVariable.instance(ID, ValueType.FLOAT, 0D, PREFIX + ID, PREFIX + ID + ".description");

    private ModifierOwnTime()
    {}

    /**
     * @param overrides   the rule overrides in force for this evaluation, or {@code null}
     * @param instanceId  instance id of the modifier
     * @param defaultTick the tick the walk chose for the modifier
     * @return the tick the modifier reads its own keys at: the default when no rule targets {@code time}, else the default with
     *         the rules applied; never NaN or infinite (those fall back to the default), negative ticks are kept
     */
    public static float resolve(ModifierOverrides overrides, String instanceId, float defaultTick)
    {
        if (overrides == null || instanceId == null || !overrides.hasId(ID) || !overrides.has(instanceId, ID))
        {
            return defaultTick;
        }

        double value = overrides.apply(instanceId, ID, ValueType.FLOAT, defaultTick);

        return Double.isFinite(value) && Math.abs(value) <= Float.MAX_VALUE ? (float) value : defaultTick;
    }

    /** {@link #resolve} with the overrides the host evaluation left on {@code maps}. */
    public static float resolveHost(ModifierKeyframeMaps maps, String instanceId, float defaultTick)
    {
        return resolve(maps == null ? null : maps.getEvaluationOverrides(), instanceId, defaultTick);
    }
}
