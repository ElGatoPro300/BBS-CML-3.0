package mchorse.bbs_mod.modifiers.math;

import mchorse.bbs_mod.math.MathBuilder;
import mchorse.bbs_mod.math.Variable;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;

import java.util.List;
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
 * {@link #declare(String)}. {@code bbs.local.*} / {@code bbs.global.*} are
 * reserved for the timeline of variables.</p>
 */
public class ModifierMathBuilder extends MathBuilder
{
    public static final String INDEX = "var.index";
    public static final String COUNT = "var.count";
    public static final String T = "var.t";
    public static final String TICK = "var.tick";
    public static final String COPY_TIME = "var.copy.time";
    public static final String RANDOM = "var.random";
    public static final String OUTER_INDEX = "var.outer.index";
    public static final String OUTER_COUNT = "var.outer.count";
    public static final String OUTER_T = "var.outer.t";
    public static final String DEPTH = "var.depth";

    public static final List<String> BUILT_INS = List.of(
        INDEX, COUNT, T, TICK, COPY_TIME, RANDOM, OUTER_INDEX, OUTER_COUNT, OUTER_T, DEPTH
    );

    private static final Pattern NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)*");

    private final Variable index = this.register(INDEX);
    private final Variable count = this.register(COUNT);
    private final Variable t = this.register(T);
    private final Variable tick = this.register(TICK);
    private final Variable copyTime = this.register(COPY_TIME);
    private final Variable random = this.register(RANDOM);
    private final Variable outerIndex = this.register(OUTER_INDEX);
    private final Variable outerCount = this.register(OUTER_COUNT);
    private final Variable outerT = this.register(OUTER_T);
    private final Variable depth = this.register(DEPTH);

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
     * {@code var.depth} and {@code var.copy.time} for the current tick.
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
