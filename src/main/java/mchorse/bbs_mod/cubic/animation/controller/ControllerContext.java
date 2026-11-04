package mchorse.bbs_mod.cubic.animation.controller;

import mchorse.bbs_mod.math.IExpression;
import mchorse.bbs_mod.math.Variable;
import mchorse.bbs_mod.math.molang.MolangParser;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;

/** Per-player script memory. Game queries are supplied by an adapter. */
public final class ControllerContext
{
    private Map<String, Object> variables = new HashMap<>();
    private Map<String, Object> previousValues = Map.of();
    private final Set<String> structs = new HashSet<>();
    private final Map<String, MathCall> mathCalls = new HashMap<>();
    private final MolangParser math = new MolangParser();
    private BiFunction<String, List<Object>, Object> queries = (name, args) -> 0D;
    public double stateTime;
    public double animationTime;
    public double channelValue;
    public boolean anyFinished;
    public boolean allFinished;
    private int renderDepth;

    private record MathCall(IExpression expression, List<Variable> arguments)
    {
    }

    public static double number(Object value)
    {
        return value instanceof Number ? ((Number) value).doubleValue() : 0D;
    }

    public static boolean truth(Object value)
    {
        return value instanceof Number && Double.isFinite(number(value)) && number(value) != 0D;
    }

    public static String normalize(String name)
    {
        name = name.toLowerCase(Locale.ROOT);
        if (name.startsWith("v.")) return "variable." + name.substring(2);
        if (name.startsWith("t.")) return "temp." + name.substring(2);
        if (name.startsWith("q.")) return "query." + name.substring(2);
        if (name.startsWith("c.")) return "context." + name.substring(2);
        return name;
    }

    public void queries(BiFunction<String, List<Object>, Object> queries)
    {
        this.queries = queries;
    }

    public void beginFrame()
    {
        this.previousValues = new HashMap<>(this.variables);
        this.variables.keySet().removeIf(name -> name.startsWith("temp."));
    }

    /** Render evaluation cannot change tick state or depend on the number of render passes. */
    public Scope render(float partialTick)
    {
        Scope scope = new Scope(this.renderDepth > 0);
        if (this.renderDepth > 0)
        {
            this.renderDepth++;
            return scope;
        }
        this.variables = new HashMap<>(this.variables);
        if (this.renderDepth == 0)
        {
            this.variables.replaceAll((name, value) ->
            {
                Object previous = this.previousValues.get(name);
                if (!name.startsWith("variable.") || !(value instanceof Number) || !(previous instanceof Number)) return value;
                double a = number(previous);
                double b = number(value);
                if ((a == 0D || a == 1D) && (b == 0D || b == 1D)) return value;
                return a + (b - a) * partialTick;
            });
        }
        this.renderDepth++;
        return scope;
    }

    public final class Scope implements AutoCloseable
    {
        private final Map<String, Object> saved = ControllerContext.this.variables;
        private final Set<String> savedStructs;
        private final boolean nested;
        private final double savedTime = ControllerContext.this.animationTime;
        private final double savedStateTime = ControllerContext.this.stateTime;
        private final double savedChannel = ControllerContext.this.channelValue;

        private Scope(boolean nested)
        {
            this.nested = nested;
            this.savedStructs = nested ? null : new HashSet<>(ControllerContext.this.structs);
        }

        @Override
        public void close()
        {
            if (!this.nested)
            {
                ControllerContext.this.variables = this.saved;
                ControllerContext.this.structs.clear();
                ControllerContext.this.structs.addAll(this.savedStructs);
            }
            ControllerContext.this.animationTime = this.savedTime;
            ControllerContext.this.stateTime = this.savedStateTime;
            ControllerContext.this.channelValue = this.savedChannel;
            ControllerContext.this.renderDepth--;
        }
    }

    public Object get(String name)
    {
        name = normalize(name);
        if (name.startsWith("query.")) return this.call(name, List.of());
        if (name.equals("math.pi")) return Math.PI;
        if (name.equals("this")) return this.channelValue;
        Object value = this.variables.get(name);
        if (this.structs.contains(name))
        {
            String prefix = name + ".";
            Map<String, Object> fields = new HashMap<>();
            for (Map.Entry<String, Object> entry : this.variables.entrySet())
            {
                if (entry.getKey().startsWith(prefix)) fields.put(entry.getKey().substring(prefix.length()), entry.getValue());
            }
            if (!fields.isEmpty())
            {
                if (value instanceof Map) ((Map<?, ?>) value).forEach((key, child) -> fields.putIfAbsent(key.toString(), child));
                return fields;
            }
        }
        if (value != null) return value;
        int dot = name.lastIndexOf('.');
        while (dot > 0)
        {
            Object parent = this.variables.get(name.substring(0, dot));
            if (parent instanceof Map)
            {
                Object direct = ((Map<?, ?>) parent).get(name.substring(dot + 1));
                if (direct != null) return direct;
                Object child = parent;
                for (String key : name.substring(dot + 1).split("\\."))
                {
                    child = child instanceof Map ? ((Map<?, ?>) child).get(key) : null;
                }
                if (child != null) return child;
            }
            dot = name.lastIndexOf('.', dot - 1);
        }
        return null;
    }

    public Object set(String name, Object value)
    {
        name = normalize(name);
        String prefix = name + ".";
        if (this.structs.remove(name)) this.variables.keySet().removeIf(key -> key.startsWith(prefix));
        int dot = name.lastIndexOf('.');
        while (dot > name.indexOf('.'))
        {
            this.structs.add(name.substring(0, dot));
            dot = name.lastIndexOf('.', dot - 1);
        }
        if (value instanceof Number && !Double.isFinite(number(value))) value = 0D;
        this.variables.put(name, value == null ? 0D : value);
        return value;
    }

    public Map<String, Object> snapshot()
    {
        return new LinkedHashMap<>(this.variables);
    }

    public Object call(String name, List<Object> arguments)
    {
        name = normalize(name);
        return switch (name)
        {
            case "query.state_time" -> this.stateTime;
            case "query.anim_time" -> this.animationTime;
            case "query.any_animation_finished" -> this.anyFinished ? 1D : 0D;
            case "query.all_animations_finished" -> this.allFinished ? 1D : 0D;
            case "query.any" -> arguments.size() > 1 && arguments.subList(1, arguments.size()).contains(arguments.get(0)) ? 1D : 0D;
            case "query.in_range" -> arguments.size() == 3 && number(arguments.get(0)) >= number(arguments.get(1)) && number(arguments.get(0)) <= number(arguments.get(2)) ? 1D : 0D;
            default -> name.startsWith("math.") ? this.math(name, arguments) : this.queries.apply(name.substring(name.startsWith("query.") ? 6 : 0), arguments);
        };
    }

    private double math(String name, List<Object> values)
    {
        if (name.equals("math.sign")) return Math.signum(number(values.get(0)));
        if (name.equals("math.min_angle")) return ((number(values.get(0)) + 180D) % 360D + 360D) % 360D - 180D;
        if (name.equals("math.pi")) return Math.PI;
        String key = name + "/" + values.size();
        MathCall call = this.mathCalls.get(key);
        if (call == null)
        {
            List<Variable> arguments = new ArrayList<>();
            List<String> names = new ArrayList<>();
            for (int i = 0; i < values.size(); i++)
            {
                String argument = "controller_arg_" + i;
                arguments.add(this.math.getOrCreateVariable(argument));
                names.add(argument);
            }
            try
            {
                call = new MathCall(this.math.parse(name + "(" + String.join(",", names) + ")"), arguments);
            }
            catch (Exception error)
            {
                throw new IllegalArgumentException("Unsupported controller math: " + name, error);
            }
            this.mathCalls.put(key, call);
        }
        for (int i = 0; i < values.size(); i++) call.arguments().get(i).set(number(values.get(i)));
        double result = call.expression().get().doubleValue();
        return Double.isFinite(result) ? result : 0D;
    }
}
