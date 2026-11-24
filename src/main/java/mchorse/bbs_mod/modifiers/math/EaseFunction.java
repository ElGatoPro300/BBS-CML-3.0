package mchorse.bbs_mod.modifiers.math;

import mchorse.bbs_mod.math.IExpression;
import mchorse.bbs_mod.math.MathBuilder;
import mchorse.bbs_mod.math.Operation;
import mchorse.bbs_mod.math.functions.Function;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;

/**
 * {@code ease("sine_inout", t)}: the named interpolation applied to {@code t}
 * clamped to 0..1, from 0 to 1. Names are the keys of {@link Interpolations#MAP}.
 */
public class EaseFunction extends Function
{
    private final IInterp interp;

    public EaseFunction(MathBuilder builder, IExpression[] expressions, String name) throws Exception
    {
        super(builder, expressions, name);

        IExpression first = expressions[0].get();

        if (first.isNumber())
        {
            throw new Exception("Function '" + name + "' needs an interpolation name in quotes as its first argument!");
        }

        this.interp = Interpolations.MAP.get(first.stringValue());

        if (this.interp == null)
        {
            throw new Exception("Unknown interpolation '" + first.stringValue() + "'!");
        }
    }

    @Override
    public int getRequiredArguments()
    {
        return 2;
    }

    @Override
    public IExpression get()
    {
        this.result.set(this.doubleValue());

        return this.result;
    }

    @Override
    public boolean isNumber()
    {
        return true;
    }

    @Override
    public double doubleValue()
    {
        double t = Math.max(0D, Math.min(1D, this.getArg(1).doubleValue()));

        return this.interp.interpolate(0D, 1D, t);
    }

    @Override
    public boolean booleanValue()
    {
        return Operation.isTrue(this.doubleValue());
    }

    @Override
    public String stringValue()
    {
        return String.valueOf(this.doubleValue());
    }
}
