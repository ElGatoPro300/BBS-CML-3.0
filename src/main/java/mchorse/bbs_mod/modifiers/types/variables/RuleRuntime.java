package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.film.variables.FilmVariablesLookup;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableRegistry;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.math.ModifierFormula;
import mchorse.bbs_mod.modifiers.math.ModifierMathBuilder;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overrides.ModifierOwnTime;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.trail.TrailLimbVariable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Evaluation cache of one {@link VariablesModifier}: the formula builder with
 * the variable names visible to its rules (its own, plus the published ones of
 * the other Variables modifiers of the host), compiled formulas and parsed
 * patterns. Rebuilt when the visible names change. Not thread-safe; one per
 * modifier instance, used by the host that evaluates it.
 */
final class RuleRuntime
{
    private record Binding(VariablesModifier owner, DeclaredVariable variable, List<String> names)
    {
    }

    private ModifierMathBuilder builder = new ModifierMathBuilder();
    private final Map<String, ModifierFormula> formulas = new HashMap<>();
    private final Map<String, double[]> patterns = new HashMap<>();
    private final List<Binding> bindings = new ArrayList<>();
    private final Map<String, Double> values = new LinkedHashMap<>();
    private String signature = null;
    /** The variables of the timeline at the tick of the last {@link #load}: what {@code bbs.local.*} / {@code bbs.global.*} read. */
    private FilmVariablesLookup timeline = FilmVariablesLookup.NONE;

    /** The timeline variables the rules of the last {@link #load} asked for that could not be read (read as 0). */
    List<String> missing()
    {
        return new ArrayList<>(this.timeline.missing());
    }

    /** Value of every visible variable at the last {@link #load}, by its bare formula name. */
    Map<String, Double> values()
    {
        return this.values;
    }

    ModifierMathBuilder builder()
    {
        return this.builder;
    }

    /** Declares the visible variable names for {@code self} among the host's modifiers. */
    void sync(VariablesModifier self, List<Modifier> ordered)
    {
        StringBuilder key = new StringBuilder();
        List<Binding> next = new ArrayList<>();

        for (Modifier modifier : ordered)
        {
            if (!(modifier instanceof VariablesModifier owner))
            {
                continue;
            }

            for (DeclaredVariable variable : owner.variables.getAllTyped())
            {
                if (owner != self && !variable.published.get())
                {
                    continue;
                }

                List<String> names = new ArrayList<>();
                String name = variable.name.get();

                if (name.isEmpty())
                {
                    continue;
                }

                names.add("var." + name);

                if (variable.published.get())
                {
                    names.add("var." + owner.name.get() + "." + name);
                }

                next.add(new Binding(owner, variable, names));
                key.append(owner.instanceId.get()).append(':').append(variable.uid.get()).append(':')
                    .append(String.join(",", names)).append(';');
            }
        }

        Map<String, Double> instanceDefaults = new LinkedHashMap<>();

        for (Modifier modifier : ordered)
        {
            IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

            if (type == null)
            {
                continue;
            }

            for (ExposedVariable variable : ExposedVariableRegistry.INSTANCE.variablesOf(type))
            {
                /* The time of a modifier is a target only: it is not a value a formula reads (its default is the tick the walk chose) */
                if (variable.isWritable() && !ModifierOwnTime.ID.equals(variable.id()) && instanceDefaults.putIfAbsent(variable.id(), variable.defaultValue()) == null)
                {
                    key.append('i').append(variable.id()).append(';');
                }
            }
        }

        String signature = key.toString();

        if (signature.equals(this.signature))
        {
            return;
        }

        this.signature = signature;
        this.builder = new ModifierMathBuilder();
        this.builder.setInstanceNames(
            (id) -> instanceDefaults.containsKey(id) || TrailLimbVariable.isLimbId(id),
            (id) ->
            {
                TrailLimbVariable.Parsed limb = TrailLimbVariable.parse(id);

                return limb != null ? TrailLimbVariable.defaultValue(limb.kindIndex()) : instanceDefaults.getOrDefault(id, 0D);
            }
        );
        this.formulas.clear();
        this.bindings.clear();

        for (Binding binding : next)
        {
            List<String> declared = new ArrayList<>();

            for (String name : binding.names())
            {
                if (this.builder.declare(name) != null)
                {
                    declared.add(name);
                }
            }

            this.bindings.add(new Binding(binding.owner(), binding.variable(), declared));
        }
    }

    /** Sets the built-ins and every visible variable for one instance at one tick. */
    void load(
        VariablesModifier self,
        InstanceContext context,
        ModifierKeyframeContext keyContext,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        this.values.clear();

        /* The timeline variables of the host at this tick; a host with no maps (the form editor) has none and they read 0 */
        this.timeline = maps == null || keyContext == ModifierKeyframeContext.FORM_DEFAULTS ? FilmVariablesLookup.NONE : maps.variablesAt(tick);
        this.builder.load(this.timeline);
        this.builder.setInstance(context, tick);
        this.builder.setInstanceValues(context);
        this.builder.setRandom(ModifierMathBuilder.instanceRandom(
            self.instanceId.get().hashCode(), context.getIndex(), (int) Math.floor(tick)
        ));

        for (Binding binding : this.bindings)
        {
            String ownerId = binding.owner().instanceId.get();
            ModifierKeyframeBank bank = maps == null ? ModifierKeyframeBank.COMPACT : maps.getActiveBank(ownerId);
            DeclaredVariable variable = binding.variable();
            double raw = ModifierKeyframeResolver.resolveFloat(
                keyContext,
                maps,
                ModifierKeyframePaths.variablePath(ownerId, bank, variable.uid.get()),
                tick,
                variable.value.get()
            );
            double value = variable.toFormulaValue(raw);

            for (String name : binding.names())
            {
                this.builder.setDeclared(name, value);
            }

            if (!binding.names().isEmpty())
            {
                this.values.put(binding.names().get(0), value);
            }
        }
    }

    /**
     * Tells the maps of the host which timeline variables the rules could not read, once the instance is done (the warning:
     * the value was 0 and the formula went on).
     */
    void report(ModifierKeyframeMaps maps)
    {
        List<String> missing = this.timeline.missing();

        if (maps != null && !missing.isEmpty())
        {
            maps.noteVariableIssues(missing);
        }
    }

    ModifierFormula formula(String text)
    {
        String key = text == null ? "" : text;
        ModifierFormula formula = this.formulas.get(key);

        if (formula == null)
        {
            formula = ModifierFormula.compile(this.builder, key);
            this.formulas.put(key, formula);

            /* The formula may have named timeline variables for the first time: they take their value now, not a frame later */
            this.builder.load(this.timeline);
        }

        return formula;
    }

    /** Numbers of a comma separated pattern; entries that are not numbers count as 0. */
    double[] pattern(String text)
    {
        return this.patterns.computeIfAbsent(text == null ? "" : text, (t) ->
        {
            String[] parts = t.split(",");
            List<Double> values = new ArrayList<>();

            for (String part : parts)
            {
                String trimmed = part.trim();

                if (trimmed.isEmpty())
                {
                    continue;
                }

                try
                {
                    values.add(Double.parseDouble(trimmed));
                }
                catch (NumberFormatException e)
                {
                    values.add(0D);
                }
            }

            double[] out = new double[values.size()];

            for (int i = 0; i < out.length; i++)
            {
                out[i] = values.get(i);
            }

            return out;
        });
    }

    /** Whether every entry of the pattern is a number (for the red mark in the UI). */
    static boolean isValidPattern(String text)
    {
        if (text == null || text.trim().isEmpty())
        {
            return false;
        }

        for (String part : text.split(","))
        {
            try
            {
                Double.parseDouble(part.trim());
            }
            catch (NumberFormatException e)
            {
                return false;
            }
        }

        return true;
    }
}
