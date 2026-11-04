package mchorse.bbs_mod.modifiers.math;

import mchorse.bbs_mod.film.variables.VariableScope;
import mchorse.bbs_mod.math.MathBuilder;
import mchorse.bbs_mod.math.Variable;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import java.util.regex.Pattern;

/**
 * Modifier Math profile: the shared math engine restricted to deterministic
 * functions, with the {@code var.*} namespace of a modifier host. One builder
 * per evaluator (it holds the current variable values; not thread-safe).
 *
 * <p>Built-ins: {@code var.index}, {@code var.count}, {@code var.t} (0..1 over
 * the instances), {@code var.tick}, {@code var.copy.time} and
 * {@code var.random} (the caller supplies a value in [0, 1) that is
 * deterministic per instance and tick). Declared variables are added with
 * {@link #declare(String)}. {@code bbs.local.<id>} / {@code bbs.global.<id>} are the
 * variables of the timeline: the builder creates them when a formula names them and
 * {@link #getTimelineVariables()} gives them to the caller, which fills them from a
 * {@code FilmVariablesLookup}.</p>
 */
public class ModifierMathBuilder extends MathBuilder
{
    public static final String INDEX = "var.index";
    public static final String COUNT = "var.count";
    public static final String T = "var.t";
    public static final String TICK = "var.tick";
    public static final String COPY_TIME = "var.copy.time";
    public static final String COPY_LIFE = "var.copy.life";
    public static final String RANDOM = "var.random";
    public static final String OUTER_INDEX = "var.outer.index";
    public static final String OUTER_COUNT = "var.outer.count";
    public static final String OUTER_T = "var.outer.t";
    public static final String DEPTH = "var.depth";

    public static final List<String> BUILT_INS = List.of(
        INDEX, COUNT, T, TICK, COPY_TIME, COPY_LIFE, RANDOM, OUTER_INDEX, OUTER_COUNT, OUTER_T, DEPTH
    );

    private static final Pattern NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)*");

    private final Variable index = this.register(INDEX);
    private final Variable count = this.register(COUNT);
    private final Variable t = this.register(T);
    private final Variable tick = this.register(TICK);
    private final Variable copyTime = this.register(COPY_TIME);
    private final Variable copyLife = this.register(COPY_LIFE);
    private final Variable random = this.register(RANDOM);
    private final Variable outerIndex = this.register(OUTER_INDEX);
    private final Variable outerCount = this.register(OUTER_COUNT);
    private final Variable outerT = this.register(OUTER_T);
    private final Variable depth = this.register(DEPTH);

    /* Instance variables of the host's generators (var.opacity, var.limb.<bone>...): created when a formula names them. */
    private final Map<String, Variable> instanceVariables = new LinkedHashMap<>();
    private Predicate<String> instanceNames = (id) -> false;
    private ToDoubleFunction<String> instanceDefaults = (id) -> 0D;
    private InstanceContext currentInstance;
    /** The timeline variables ({@code bbs.local.*}, {@code bbs.global.*}) the formula has named, by formula name. */
    private final Map<String, Variable> timelineVariables = new LinkedHashMap<>();

    public ModifierMathBuilder()
    {
        super();

        /* Non-deterministic or string functions do not belong to modifier math. */
        for (String name : new String[] {"random", "randomi", "roll", "rolli", "str_contains", "str_starts", "str_ends", "lerprotate"})
        {
            this.functions.remove(name);
        }

        this.functions.put("ease", EaseFunction.class);
        this.functions.put("rand", RandFunction.class);
    }

    /**
     * Deterministic value in [0, 1) from a seed (splitmix64 finaliser).
     */
    public static double unit(long seed)
    {
        long z = seed + 0x9E3779B97F4A7C15L;

        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        z = z ^ (z >>> 31);

        return (z >>> 11) * 0x1.0p-53;
    }

    /**
     * Deterministic {@code var.random} for an instance at a tick.
     */
    public static double instanceRandom(long seed, int index, int tick)
    {
        return unit(seed * 1_000_003L + index * 7919L + tick);
    }

    public static boolean isValidName(String name)
    {
        return name != null && NAME.matcher(name).matches();
    }

    public static boolean isBuiltIn(String name)
    {
        return BUILT_INS.contains(name);
    }

    public void setInstance(int index, int count)
    {
        this.index.set(index);
        this.count.set(count);
        this.t.set(count > 1 ? (double) index / (count - 1) : 0D);
    }

    /**
     * Sets the instance variables from a context: {@code var.index},
     * {@code var.count}, {@code var.t} of the innermost generator, the
     * {@code var.outer.*} of the generator above it (0, 1, 0 when none),
     * {@code var.depth}, {@code var.copy.time} and {@code var.copy.life} for the current tick.
     */
    public void setInstance(InstanceContext context, double tick)
    {
        this.setInstance(context.getIndex(), context.getCount());
        this.depth.set(context.getDepth());

        InstanceContext outer = context.getParent();
        boolean has = outer != null && outer.getParent() != null;

        this.outerIndex.set(has ? outer.getIndex() : 0);
        this.outerCount.set(has ? outer.getCount() : 1);
        this.outerT.set(has ? outer.getT() : 0D);
        this.tick.set(tick);
        this.copyTime.set(context.copyTime(tick));
        this.copyLife.set(context.getLife());
    }

    /**
     * Makes the instance variables of a host readable in formulas as
     * {@code var.<id>}. Only names the formula uses are created.
     *
     * @param isInstance whether an id (without {@code var.}) is an instance variable
     * @param defaultOf  value of an id when the instance has none set
     */
    public void setInstanceNames(Predicate<String> isInstance, ToDoubleFunction<String> defaultOf)
    {
        this.instanceNames = isInstance;
        this.instanceDefaults = defaultOf;
    }

    /** Loads the values the instance carries (a missing one reads its default). */
    public void setInstanceValues(InstanceContext context)
    {
        this.currentInstance = context;

        for (Map.Entry<String, Variable> entry : this.instanceVariables.entrySet())
        {
            entry.getValue().set(context.get(entry.getKey(), this.instanceDefaults.applyAsDouble(entry.getKey())));
        }
    }

    @Override
    protected Variable getVariable(String name)
    {
        Variable variable = super.getVariable(name);

        if (variable == null && name.startsWith("bbs.") && VariableScope.of(name) != null)
        {
            /* A variable of the timeline: created when the formula names it, filled by the caller from its lookup */
            variable = this.register(name);
            this.timelineVariables.put(name, variable);

            return variable;
        }

        if (variable != null || !name.startsWith("var."))
        {
            return variable;
        }

        String id = name.substring(4);

        if (!this.instanceNames.test(id))
        {
            return null;
        }

        variable = this.register(name);
        this.instanceVariables.put(id, variable);
        double fallback = this.instanceDefaults.applyAsDouble(id);

        variable.set(this.currentInstance == null ? fallback : this.currentInstance.get(id, fallback));

        return variable;
    }

    /**
     * The timeline variables the formulas parsed so far have named ({@code bbs.local.<id>}, {@code bbs.global.<id>}), by formula
     * name. The caller sets each one from its {@code FilmVariablesLookup} before evaluating.
     */
    public Map<String, Variable> getTimelineVariables()
    {
        return this.timelineVariables;
    }

    /** Whether a formula may name the variable (created on demand for instance variables). */
    public boolean hasVariable(String name)
    {
        return this.getVariable(name) != null;
    }

    public void setTick(double tick)
    {
        this.tick.set(tick);
    }

    public void setCopyTime(double copyTime)
    {
        this.copyTime.set(copyTime);
    }

    /** {@code value} in [0, 1), see {@link #instanceRandom}. */
    public void setRandom(double value)
    {
        this.random.set(value);
    }

    /**
     * Registers a variable usable in formulas under {@code name}.
     *
     * @return the variable, or {@code null} when the name is invalid, reserved
     *         (built-in, {@code bbs.*}) or already declared
     */
    public Variable declare(String name)
    {
        if (!isValidName(name) || isBuiltIn(name) || name.startsWith("bbs.") || this.variables.containsKey(name))
        {
            return null;
        }

        return this.register(name);
    }

    public void setDeclared(String name, double value)
    {
        Variable variable = this.variables.get(name);

        if (variable != null)
        {
            variable.set(value);
        }
    }
}
