package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.modifiers.ModifierProfiler;
import mchorse.bbs_mod.modifiers.formula.FormulaModifier;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder;
import mchorse.bbs_mod.modifiers.runtime.ModifierFrameCache;
import mchorse.bbs_mod.modifiers.runtime.ModifierFrameClock;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;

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

    /**
     * Rules for the original form (the root instance, no copy). A walk that runs for the copies of a generator (a Trail, a
     * future Array) must use {@link #prepareForInstance} or {@link #prepareAtPresent}: there is no overload that takes an
     * instance and a bare tick, so the time of a copy cannot be passed by mistake.
     */
    public static void prepare(
        ModifierKeyframeMaps maps,
        ModifierKeyframeContext keyContext,
        float tick,
        List<Modifier> ordered
    )
    {
        prepareAtPresent(maps, keyContext, tick, ordered, InstanceContext.ROOT);
    }

    /**
     * Same, for a caller that holds the time a copy <em>shows</em> (the shifted tick of its frame) and not the present: the rules
     * of an instance read the present, like the Trail planner does, so {@code var.tick} is the same for every copy and
     * {@code var.copy.time} is the time the copy shows. The original (the root instance) is not shifted.
     *
     * @param copyTick the time the copy shows
     */
    public static void prepareForInstance(
        ModifierKeyframeMaps maps,
        ModifierKeyframeContext keyContext,
        float copyTick,
        List<Modifier> ordered,
        InstanceContext instance
    )
    {
        prepareAtPresent(maps, keyContext, (float) (copyTick + instance.getTimeOffset()), ordered, instance);
    }

    /**
     * {@link #prepareForInstance} for the walks of a form, with the instance of its playback frame: the rules are evaluated once
     * per arming of the frame in a frame of the client, and the other walks of that arming (the pose and every capability) put
     * the same result back on the maps instead of evaluating them again. The Math and Replace modifiers are synced every time,
     * as before.
     *
     * @param owner        the stack of the form that owns the evaluation (the root of the tree)
     * @param contextStack the context stack of the host, or {@code null}
     */
    public static void prepareForFrame(
        ModifierPlaybackFrame frame,
        ModifierKeyframeMaps maps,
        ModifierKeyframeContext keyContext,
        float copyTick,
        ModifierStack owner,
        ModifierStack contextStack
    )
    {
        List<Modifier> ordered = ModifierEvaluationOrder.merge(owner, contextStack);

        if (!ModifierFrameCache.enabled())
        {
            prepareForInstance(maps, keyContext, copyTick, ordered, frame.getInstance());

            return;
        }

        ModifierFrameCache cache = frame.getCache();
        long clock = ModifierFrameClock.frame();
        int generation = frame.getGeneration();

        if (cache.hasRules(clock, generation, maps, keyContext, copyTick, owner, contextStack))
        {
            syncFormulas(ordered);

            if (maps != null)
            {
                maps.setEvaluationOverrides(cache.rulesOverrides());
            }

            ModifierProfiler.count(ModifierProfiler.Section.RULES_REUSED);

            return;
        }

        prepareForInstance(maps, keyContext, copyTick, ordered, frame.getInstance());
        cache.storeRules(clock, generation, maps, keyContext, copyTick, owner, contextStack, maps == null ? null : maps.getEvaluationOverrides());
    }

    /**
     * Same, for a caller that already holds the present time of the host (the tick the Trail planner works at).
     *
     * @param present  the present time of the host, the same for every copy
     * @param instance the instance of a generator (a Trail copy) the rules are evaluated for
     */
    public static void prepareAtPresent(
        ModifierKeyframeMaps maps,
        ModifierKeyframeContext keyContext,
        float present,
        List<Modifier> ordered,
        InstanceContext instance
    )
    {
        long start = ModifierProfiler.start();

        syncFormulas(ordered);

        if (maps != null)
        {
            maps.setEvaluationOverrides(ModifierRuleEvaluator.evaluate(ordered, instance, keyContext, maps, present));
        }

        ModifierProfiler.end(ModifierProfiler.Section.RULES, start);
    }

    /** The Math and Replace modifiers read the variables the Variables modifiers of the host publish, with or without keys. */
    private static void syncFormulas(List<Modifier> ordered)
    {
        for (Modifier modifier : ordered)
        {
            if (modifier instanceof FormulaModifier formula)
            {
                formula.sync(ordered);
            }
        }
    }
}
