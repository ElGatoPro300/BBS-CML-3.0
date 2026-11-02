package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.modifiers.instances.InstanceContext;

import java.util.List;

/**
 * A generator of copies bound to its settings and host: for one tick it decides
 * which instances are drawn and what each one shows. The Trail plans copies along
 * time ({@link TrailPlanner#of}); other generators plan them in space. The result
 * keeps the contract of {@link TrailPlanner#plan}: index 0 is the original and
 * the rest follow from the newest to the oldest. Zero-UI.
 */
@FunctionalInterface
public interface CopyPlanner
{
    /**
     * @param tick   the tick the plan is made at
     * @param parent context of an outer generator ({@link InstanceContext#ROOT} when none)
     */
    List<TrailInstance> plan(double tick, InstanceContext parent);
}
