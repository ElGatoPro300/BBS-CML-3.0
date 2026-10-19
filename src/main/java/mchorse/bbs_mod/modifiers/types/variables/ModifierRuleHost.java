package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;

import java.util.List;

/**
 * Entry point for the evaluation paths: evaluates the rules of the host's
 * Variables modifiers for the root instance and leaves the result on the host's
 * keyframe maps, where the modifiers' parameter resolution picks it up (see
 * {@link ModifierKeyframeMaps#getEvaluationOverrides()}). Call it before
 * resolving parameters, once per evaluation; it clears the previous result
 * when there are no rules.
 */
public final class ModifierRuleHost
{
    private ModifierRuleHost()
    {
    }

    public static void prepare(
        ModifierKeyframeMaps maps,
        ModifierKeyframeContext keyContext,
        float tick,
        List<Modifier> ordered
    )
    {
        prepare(maps, keyContext, tick, ordered, InstanceContext.ROOT);
    }

    /**
     * @param instance the instance of a generator (a Trail copy) the rules are evaluated for
     */
    public static void prepare(
        ModifierKeyframeMaps maps,
        ModifierKeyframeContext keyContext,
        float tick,
        List<Modifier> ordered,
        InstanceContext instance
    )
    {
        if (maps == null)
        {
            return;
        }

        maps.setEvaluationOverrides(ModifierRuleEvaluator.evaluate(ordered, instance, keyContext, maps, tick));
    }
}
