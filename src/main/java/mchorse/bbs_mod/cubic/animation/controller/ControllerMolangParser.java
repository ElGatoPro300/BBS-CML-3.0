package mchorse.bbs_mod.cubic.animation.controller;

import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.math.molang.expressions.MolangExpression;

import java.util.LinkedHashMap;
import java.util.Map;

/** Opt-in parser for imported assets. A render pass binds its actor's private context. */
public final class ControllerMolangParser extends MolangParser
{
    private ControllerContext context = new ControllerContext();
    private final Map<String, ControllerScript> scripts = new LinkedHashMap<>();
    private final Map<String, String> failures = new LinkedHashMap<>();

    public ControllerContext bind(ControllerContext context)
    {
        ControllerContext previous = this.context;
        this.context = context;
        return previous;
    }

    public ControllerScript compile(String source)
    {
        try
        {
            return this.scripts.computeIfAbsent(source, ControllerScript::new);
        }
        catch (RuntimeException error)
        {
            this.failures.put(source, error.getMessage());
            throw new IllegalArgumentException("Invalid controller script: " + source, error);
        }
    }

    public Map<String, String> failures()
    {
        return Map.copyOf(this.failures);
    }

    @Override
    public void setValue(String name, double value)
    {
        if (ControllerContext.normalize(name).equals("query.anim_time")) this.context.animationTime = value;
        super.setValue(name, value);
    }

    @Override
    public MolangExpression parseExpression(String source)
    {
        ControllerScript script = this.compile(source);
        return new MolangExpression(this)
        {
            @Override
            public double get()
            {
                return script.number(ControllerMolangParser.this.context);
            }

            @Override
            public String toString()
            {
                return source;
            }
        };
    }
}
