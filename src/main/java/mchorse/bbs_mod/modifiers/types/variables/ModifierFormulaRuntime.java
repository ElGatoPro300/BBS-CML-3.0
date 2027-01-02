package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.film.variables.FilmVariablesLookup;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableRegistry;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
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
 * Evaluation cache of a modifier that evaluates formulas (a {@link VariablesModifier} for its rules, the Math and Replace modifiers
 * for their value): the formula builder with the variable names visible to the formulas (the published ones of the Variables modifiers
 * of the host, plus the own ones of a Variables modifier when it is the owner), compiled formulas, the built-ins and the timeline
 * variables of a tick. Rebuilt when the visible names change. Not thread-safe; one per modifier instance, used by the host that
 * evaluates it.
 *
 * <p>With {@code withBase} the builder also knows {@code var.value}, the base value of the component a formula is writing (set
 * with {@link #setBase}); the rules do not have it, so a rule formula that names it stays an unknown variable.</p>
 */
public class ModifierFormulaRuntime
{
    /** The base value of the component being written, when the runtime offers it. */
    public static final String BASE = "var.value";

    private record Binding(VariablesModifier owner, DeclaredVariable variable, List<String> names)
    {
    }

    /** What was made for some visible names. */
    private static final class Names
    {
        private final ModifierMathBuilder builder = new ModifierMathBuilder();
        private final Map<String, ModifierFormula> formulas = new HashMap<>();
        private final List<Binding> bindings = new ArrayList<>();
    }

    /** How many sets of names are kept: what is over the body parts is worked out with the modifiers of each one of them in turn. */
    private static final int KEPT_NAMES = 16;

    private final Map<String, Names> known = new HashMap<>();
    private Names names = new Names();
    private final Map<String, Double> values = new LinkedHashMap<>();
    private String signature = null;
    private final boolean withBase;
    /** The variables of the timeline at the tick of the last {@link #load}: what {@code bbs.local.*} / {@code bbs.global.*} read. */
    private FilmVariablesLookup timeline = FilmVariablesLookup.NONE;

    public ModifierFormulaRuntime()
    {
        this(false);
    }

    /** @param withBase whether formulas may read {@code var.value} (the base value of the component they write) */
    public ModifierFormulaRuntime(boolean withBase)
    {
        this.withBase = withBase;
    }

    /** The timeline variables the formulas of the last {@link #load} asked for that could not be read (read as 0). */
    public List<String> missing()
    {
        return new ArrayList<>(this.timeline.missing());
    }

    /** Value of every visible variable at the last {@link #load}, by its bare formula name. */
    public Map<String, Double> values()
    {
        return this.values;
    }

    public ModifierMathBuilder builder()
    {
        return this.names.builder;
    }

    /** Declares the variable names that a modifier sees among the ones of its host: its own, and the published ones that reach it ({@link RuleReach}). */
    public void sync(Modifier reader, List<Modifier> ordered)
    {
        StringBuilder key = new StringBuilder();
        List<Binding> next = new ArrayList<>();

        for (Modifier modifier : ordered)
        {
            if (!(modifier instanceof VariablesModifier owner))
            {
                continue;
            }

            if (reader != null && !RuleReach.reaches(owner, reader))
            {
                continue;
            }

            for (DeclaredVariable variable : owner.variables.getAllTyped())
            {
                if (owner != reader && !variable.published.get())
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
            this.point(next);

            return;
        }

        this.signature = signature;

        Names names = this.known.get(signature);

        if (names == null)
        {
            /* While a name is typed every letter is another one */
            if (this.known.size() >= KEPT_NAMES)
            {
                this.known.clear();
            }

            names = this.make(next, instanceDefaults);
            this.known.put(signature, names);
        }

        this.names = names;
        this.point(next);
    }

    private Names make(List<Binding> bindings, Map<String, Double> instanceDefaults)
    {
        Names names = new Names();

        names.builder.setInstanceNames(
            (id) -> instanceDefaults.containsKey(id) || TrailLimbVariable.isLimbId(id),
            (id) ->
            {
                TrailLimbVariable.Parsed limb = TrailLimbVariable.parse(id);

                return limb != null ? TrailLimbVariable.defaultValue(limb.kindIndex()) : instanceDefaults.getOrDefault(id, 0D);
            }
        );

        for (Binding binding : bindings)
        {
            List<String> declared = new ArrayList<>();

            for (String name : binding.names())
            {
                if (names.builder.declare(name) != null)
                {
                    declared.add(name);
                }
            }

            names.bindings.add(new Binding(binding.owner(), binding.variable(), declared));
        }

        /* A variable the user named "value" keeps the name: declare() refuses an existing one */
        if (this.withBase)
        {
            names.builder.declare(BASE);
        }

        return names;
    }

    /** The same variables can be other objects, after an undo or a change of form. */
    private void point(List<Binding> next)
    {
        List<Binding> bindings = this.names.bindings;

        for (int i = 0; i < bindings.size(); i++)
        {
            Binding from = bindings.get(i);
            Binding to = next.get(i);

            if (from.variable() != to.variable() || from.owner() != to.owner())
            {
                bindings.set(i, new Binding(to.owner(), to.variable(), from.names()));
            }
        }
    }

    /** The value of {@code var.value} for the next evaluations (the base value of the component being written). */
    public void setBase(double value)
    {
        this.names.builder.setDeclared(BASE, value);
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
        this.load(self.instanceId.get().hashCode(), context, keyContext, maps, tick);
    }

    /**
     * Sets the built-ins and every visible variable for one instance at one tick.
     *
     * @param seed the seed of {@code var.random} (stable for the modifier that evaluates)
     */
    public void load(
        int seed,
        InstanceContext context,
        ModifierKeyframeContext keyContext,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        this.values.clear();

        /* The timeline variables of the host at this tick; a host with no maps (the form editor) has none and they read 0 */
        this.timeline = maps == null || keyContext == ModifierKeyframeContext.FORM_DEFAULTS ? FilmVariablesLookup.NONE : maps.variablesAt(tick);
        this.names.builder.load(this.timeline);
        this.names.builder.setInstance(context, tick);
        this.names.builder.setInstanceValues(context);
        this.names.builder.setRandom(ModifierMathBuilder.instanceRandom(
            seed, context.getIndex(), (int) Math.floor(tick)
        ));

        for (Binding binding : this.names.bindings)
        {
            String ownerId = binding.owner().instanceId.get();
            DeclaredVariable variable = binding.variable();
            double raw = ModifierKeyframeResolver.resolveFloat(
                keyContext,
                maps,
                ModifierKeyframePaths.variablePath(ownerId, variable.uid.get()),
                tick,
                variable.value.get()
            );
            double value = variable.toFormulaValue(raw);

            for (String name : binding.names())
            {
                this.names.builder.setDeclared(name, value);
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
    public void report(ModifierKeyframeMaps maps)
    {
        List<String> missing = this.timeline.missing();

        if (maps != null && !missing.isEmpty())
        {
            maps.noteVariableIssues(missing);
        }
    }

    public ModifierFormula formula(String text)
    {
        String key = text == null ? "" : text;
        ModifierFormula formula = this.names.formulas.get(key);

        if (formula == null)
        {
            formula = ModifierFormula.compile(this.names.builder, key);
            this.names.formulas.put(key, formula);

            /* The formula may have named timeline variables for the first time: they take their value now, not a frame later */
            this.names.builder.load(this.timeline);
        }

        return formula;
    }
}
