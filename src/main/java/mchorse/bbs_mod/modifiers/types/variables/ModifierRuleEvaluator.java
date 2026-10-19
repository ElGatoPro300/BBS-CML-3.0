package mchorse.bbs_mod.modifiers.types.variables;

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

import java.util.List;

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
        if (!hasRules(ordered))
        {
            return null;
        }

        ModifierOverrides overrides = null;

        for (Modifier modifier : ordered)
        {
            if (!(modifier instanceof VariablesModifier variables) || variables.rules.size() == 0)
            {
                continue;
            }

            if (!ModifierParamResolver.resolveBoolean(
                keyContext, maps, null, variables.instanceId.get(), "enabled", tick, variables.enabled.get()
            ))
            {
                continue;
            }

            RuleRuntime runtime = variables.runtime();

            runtime.sync(variables, ordered);
            runtime.load(variables, context, keyContext, maps, tick);

            for (VariableRule rule : variables.rules.getAllTyped())
            {
                if (!rule.enabled.get() || !rule.hasTarget() || find(ordered, rule.targetModifier.get()) == null)
                {
                    continue;
                }

                String owner = rule.targetModifier.get();
                String param = rule.targetParam.get();

                if (overrides != null && overrides.isStopped(owner, param))
                {
                    continue;
                }

                double[] value = new double[1];

                if (!matches(rule, runtime, context, tick, value))
                {
                    continue;
                }

                if (overrides == null)
                {
                    overrides = new ModifierOverrides();
                }

                overrides.add(owner, param, rule.getOp(), value[0]);

                if (rule.stop.get())
                {
                    overrides.stop(owner, param);
                }
            }
        }

        return overrides;
    }

    /**
     * @param out receives the value the rule writes when it matches
     */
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
