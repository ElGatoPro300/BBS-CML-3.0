package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;

/**
 * What the planner needs from the host that evaluates the Trail: when the form
 * began to exist, the keyed freeze switch, and the rule overrides per copy.
 */
public interface TrailHost
{
    /** First time the form existed (start of the replay or of the morph); copies reaching before it stay hidden. */
    double firstTick();

    /** Whether freeze mode is on at an instant (keyed, held between keys). */
    boolean freezeAt(double time);

    /** The axis copies are spaced on; plain time unless the host tabulates a warped time or a path. */
    default TrailAxis axis()
    {
        return TrailAxis.IDENTITY;
    }

    /**
     * The path length the form has travelled, for the minimum-travel threshold
     * (independent of the axis the copies are spaced on); {@code null} when
     * there is no path (the threshold is then ignored).
     */
    default TrailAxis pathAxis()
    {
        return null;
    }

    /** Instance id of the Trail (owner of the instance variables, target of the rules). */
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
}
