package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.math.ModifierFormula;
import mchorse.bbs_mod.modifiers.math.ModifierMathBuilder;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Turns the rules of the Variables modifiers of a host into the
 * {@link ModifierOverrides} for one instance at one tick. Driver model: a
 * Variables modifier may target any modifier of {@code ordered} whatever its
 * position; its position only orders it against other Variables modifiers.
 * Rules run top to bottom and accumulate; a matching rule with "stop" ends the
 * chain for its target. Zero-UI.
 */
public final class ModifierRuleEvaluator
{
    private ModifierRuleEvaluator()
    {
    }

    /** Whether any Variables modifier of the list has a rule (cheap pre-check). */
    public static boolean hasRules(List<Modifier> ordered)
    {
        if (ordered == null)
        {
            return false;
        }

        for (Modifier modifier : ordered)
        {
            if (modifier instanceof VariablesModifier variables && variables.rules.size() > 0)
            {
                return true;
            }
        }

        return false;
    }

    /**
     * Whether any rule of the Variables modifiers of the list has this modifier as its target. A generator that no rule targets reads
     * every value of a copy from its own settings, so its planner can skip the rules altogether (they may still change other modifiers).
     */
    public static boolean targets(List<Modifier> ordered, String instanceId)
    {
        if (ordered == null || instanceId == null)
        {
            return false;
        }

        for (Modifier modifier : ordered)
        {
            if (!(modifier instanceof VariablesModifier variables))
            {
                continue;
            }

            for (VariableRule rule : variables.rules.getAllTyped())
            {
                if (rule.hasTarget() && instanceId.equals(rule.targetModifier.get()))
                {
                    return true;
                }
            }
        }

        return false;
    }

    /** What happened to a rule in a trace. */
    public enum Status
    {
        /** The rule is switched off, or its Variables modifier is. */
        INACTIVE,
        NO_TARGET,
        /** An earlier rule with "stop" already ended the chain for its target. */
        STOPPED,
        NO_MATCH,
        MATCH
    }

    /** @param value the value the rule writes (only meaningful for {@link Status#MATCH}) */
    public record RuleTrace(VariableRule rule, Status status, double value)
    {
    }

    /**
     * @param variables the variables visible to the traced modifier at the tick, by bare formula name
     * @param rules     one entry per rule of the traced modifier, in order
     * @param missing   the timeline variables ({@code bbs.local.*}, {@code bbs.global.*}) the rules asked for that could not be read;
     *                  they read 0
     */
    public record Trace(Map<String, Double> variables, List<RuleTrace> rules, List<String> missing)
    {
    }

    /**
     * Same walk as {@link #evaluate}, recording what the rules of {@code traced}
     * did for one instance (live values viewer).
     */
    public static Trace trace(
        VariablesModifier traced,
        List<Modifier> ordered,
        InstanceContext context,
        ModifierKeyframeContext keyContext,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        List<RuleTrace> rules = new ArrayList<>();

        run(ordered, context, keyContext, maps, tick, traced, rules);

        return new Trace(new LinkedHashMap<>(traced.runtime().values()), rules, traced.runtime().missing());
    }

    /**
     * @param ordered the host's modifiers in evaluation order (merged form and film / state)
     * @return the overrides, or {@code null} when no rule applies to anything
     */
    public static ModifierOverrides evaluate(
        List<Modifier> ordered,
        InstanceContext context,
        ModifierKeyframeContext keyContext,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        return hasRules(ordered) ? run(ordered, context, keyContext, maps, tick, null, null) : null;
    }

    private static ModifierOverrides run(
        List<Modifier> ordered,
        InstanceContext context,
        ModifierKeyframeContext keyContext,
        ModifierKeyframeMaps maps,
        float tick,
        VariablesModifier traced,
        List<RuleTrace> trace
    )
    {
        boolean tracedSeen = false;
        List<RuleRuntime> toReport = new ArrayList<>();

        ModifierOverrides overrides = null;

        for (Modifier modifier : ordered)
        {
            if (!(modifier instanceof VariablesModifier variables) || variables.rules.size() == 0)
            {
                continue;
            }

            boolean isTraced = variables == traced;

            tracedSeen |= isTraced;

            if (variables.isMuted() || !ModifierParamResolver.resolveBoolean(
                keyContext, maps, null, variables.instanceId.get(), "enabled", tick, variables.enabled.get()
            ))
            {
                if (isTraced)
                {
                    for (VariableRule rule : variables.rules.getAllTyped())
                    {
                        trace.add(new RuleTrace(rule, Status.INACTIVE, 0D));
                    }
                }

                continue;
            }

            RuleRuntime runtime = variables.runtime();

            runtime.sync(variables, ordered);
            runtime.load(variables, context, keyContext, maps, tick);
            toReport.add(runtime);

            for (VariableRule rule : variables.rules.getAllTyped())
            {
                if (!rule.enabled.get())
                {
                    record(trace, isTraced, rule, Status.INACTIVE, 0D);

                    continue;
                }

                Modifier target = rule.hasTarget() ? find(ordered, rule.targetModifier.get()) : null;

                if (target == null || !RuleReach.reaches(variables, target))
                {
                    record(trace, isTraced, rule, Status.NO_TARGET, 0D);

                    continue;
                }

                String owner = rule.targetModifier.get();
                String param = rule.targetParam.get();

                if (overrides != null && overrides.isStopped(owner, param))
                {
                    record(trace, isTraced, rule, Status.STOPPED, 0D);

                    continue;
                }

                double[] value = new double[1];

                if (!matches(rule, runtime, context, tick, value))
                {
                    record(trace, isTraced, rule, Status.NO_MATCH, 0D);
                    debug(rule, context, tick, Status.NO_MATCH, 0D);

                    continue;
                }

                record(trace, isTraced, rule, Status.MATCH, value[0]);
                debug(rule, context, tick, Status.MATCH, value[0]);

                if (overrides == null)
                {
                    overrides = new ModifierOverrides();
                }

                if (rule.isSetTarget())
                {
                    overrides.addSet(owner, param, rule.getSetOp(), rule.getLimbSet());
                }
                else
                {
                    overrides.add(owner, param, rule.getOp(), staticColor(rule, ordered) ? (rule.colorValue.get() & 0xFFFFFFFFL) : value[0]);
                }

                if (rule.stop.get())
                {
                    overrides.stop(owner, param);
                }
            }
        }

        for (RuleRuntime runtime : toReport)
        {
            runtime.report(maps);
        }

        if (traced != null && !tracedSeen)
        {
            /* The traced modifier is not part of this host: nothing was evaluated. */
            for (VariableRule rule : traced.rules.getAllTyped())
            {
                trace.add(new RuleTrace(rule, Status.INACTIVE, 0D));
            }
        }

        return overrides;
    }

    /*
     * Diagnostic for "a rule does not see the instance I expect": with the environment variable BBS_DEBUG_RULES=true (or the JVM
     * property bbs.debug.rules) every change of the result of a rule for an instance is printed once, with the walk that asked for it.
     */
    private static final boolean DEBUG = Boolean.getBoolean("bbs.debug.rules") || "true".equalsIgnoreCase(System.getenv("BBS_DEBUG_RULES"));
    private static final Map<String, String> DEBUG_LAST = new HashMap<>();

    private static void debug(VariableRule rule, InstanceContext context, float tick, Status status, double value)
    {
        if (!DEBUG)
        {
            return;
        }

        String key = rule.ruleId.get() + "@" + context.getIndex() + "/" + context.getCount();
        String result = status + " " + (float) value;

        if (result.equals(DEBUG_LAST.put(key, result)))
        {
            return;
        }

        String caller = StackWalker.getInstance().walk((frames) -> frames
            .map((frame) -> frame.getClassName().substring(frame.getClassName().lastIndexOf('.') + 1) + "." + frame.getMethodName())
            .filter((name) -> !name.startsWith("ModifierRule"))
            .limit(2)
            .collect(Collectors.joining(" < ")));

        System.out.println("[rules] instance " + context.getIndex() + "/" + context.getCount() + " lag " + context.getTimeOffset() + " tick " + tick
            + " -> rule " + rule.targetParam.get() + " " + result + "  (from " + caller + ")");
    }

    private static void record(List<RuleTrace> trace, boolean isTraced, VariableRule rule, Status status, double value)
    {
        if (isTraced)
        {
            trace.add(new RuleTrace(rule, status, value));
        }
    }

    /**
     * @param out receives the value the rule writes when it matches
     */
    /** Whether the rule writes a fixed value (a mode without a formula) to a color target: that value is the packed color of the rule. */
    private static boolean staticColor(VariableRule rule, List<Modifier> ordered)
    {
        RuleMode mode = rule.getMode();

        if (mode != RuleMode.EVERY_N && mode != RuleMode.EVEN_ODD && mode != RuleMode.RANGE)
        {
            return false;
        }

        return ModifierRuleTargets.typeOfTarget(find(ordered, rule.targetModifier.get()), rule.targetParam.get()) == ValueType.COLOR;
    }

    static boolean matches(VariableRule rule, RuleRuntime runtime, InstanceContext context, float tick, double[] out)
    {
        int index = context.getIndex();

        switch (rule.getMode())
        {
            case EVERY_N:
            {
                int n = Math.max(1, rule.n.get());
                int offset = rule.offset.get();

                out[0] = rule.value.get();

                return index >= offset && (index - offset) % n == 0;
            }
            case EVEN_ODD:
                out[0] = rule.value.get();

                return ("even".equals(rule.parity.get())) == (index % 2 == 0);
            case RANGE:
                out[0] = rule.value.get();

                return index >= rule.from.get() && index <= rule.to.get();
            case CURVE:
            {
                IInterp interp = Interpolations.MAP.getOrDefault(rule.interpolation.get(), Interpolations.LINEAR);

                out[0] = interp.interpolate(rule.fromValue.get(), rule.toValue.get(), Math.max(0D, Math.min(1D, context.getT())));

                return true;
            }
            case PATTERN:
            {
                double[] pattern = runtime.pattern(rule.pattern.get());

                if (pattern.length == 0)
                {
                    return false;
                }

                out[0] = pattern[Math.floorMod(index, pattern.length)];

                return true;
            }
            case RANDOM:
            {
                double min = rule.min.get();
                double max = rule.max.get();
                double random = ModifierMathBuilder.instanceRandom(
                    rule.seed.get(), index, (int) Math.floor(tick)
                );

                out[0] = min + (max - min) * random;

                return true;
            }
            default:
            {
                ModifierFormula condition = runtime.formula(rule.condition.get());
                ModifierFormula value = runtime.formula(rule.expression.get());

                if (!condition.isValid() || !value.isValid() || !condition.evaluateBoolean())
                {
                    return false;
                }

                out[0] = value.evaluate();

                return true;
            }
        }
    }

    static Modifier find(List<Modifier> ordered, String instanceId)
    {
        for (Modifier modifier : ordered)
        {
            if (modifier != null && instanceId.equals(modifier.instanceId.get()))
            {
                return modifier;
            }
        }

        return null;
    }
}
