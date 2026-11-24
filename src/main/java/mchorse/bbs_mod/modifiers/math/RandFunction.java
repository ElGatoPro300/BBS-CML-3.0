package mchorse.bbs_mod.modifiers.math;

import mchorse.bbs_mod.math.IExpression;
import mchorse.bbs_mod.math.MathBuilder;
import mchorse.bbs_mod.math.functions.NNFunction;

/**
 * {@code rand(seed)} / {@code rand(seed, seed2)}: a deterministic value in
 * [0, 1) from the arguments, so playback, scrubbing and export agree.
 */
public class RandFunction extends NNFunction
{
    public RandFunction(MathBuilder builder, IExpression[] expressions, String name) throws Exception
    {
        super(builder, expressions, name);
    }

    @Override
    public int getRequiredArguments()
    {
        return 1;
    }

    @Override
    public double doubleValue()
    {
        long seed = Double.doubleToLongBits(this.getArg(0).doubleValue());

        if (this.args.length >= 2)
        {
            seed = seed * 31L + Double.doubleToLongBits(this.getArg(1).doubleValue());
        }

        return ModifierMathBuilder.unit(seed);
    }
}
