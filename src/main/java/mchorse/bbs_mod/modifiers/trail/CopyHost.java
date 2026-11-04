package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;

/**
 * What every planner of copies needs from the host that evaluates its generator: when the form
 * began to exist, the id of the generator and the rule overrides per copy.
 */
public interface CopyHost
{
    /** First time the form existed (start of the replay or of the morph); copies reaching before it stay hidden. */
    double firstTick();

    /** Instance id of the generator (owner of the instance variables, target of the rules). */
    String generatorId();

    /**
     * Overrides the rules of the Variables modifiers produce for a copy
     * ({@link mchorse.bbs_mod.modifiers.types.variables.ModifierRuleEvaluator}),
     * or {@code null} when there are none.
     */
    default ModifierOverrides overrides(InstanceContext base, double tick)
    {
        return null;
    }

    /**
     * Whether any Variables rule targets this generator, so can change its copies. When it is {@code false} the planner does not
     * evaluate the rules for the copies, and a copy that has no past (its time is before the form existed) is hidden whatever the
     * keys say, so the rest of its values are not worked out. Conservative by default.
     */
    default boolean hasRules()
    {
        return true;
    }
}
