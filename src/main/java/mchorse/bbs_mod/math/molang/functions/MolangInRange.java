package mchorse.bbs_mod.math.molang.functions;

import mchorse.bbs_mod.math.IExpression;
import mchorse.bbs_mod.math.MathBuilder;
import mchorse.bbs_mod.math.functions.NNFunction;

/** Inclusive numeric query.in_range(value, minimum, maximum). */
public class MolangInRange extends NNFunction
{
    public MolangInRange(MathBuilder builder, IExpression[] expressions, String name) throws Exception
    {
        super(builder, expressions, name);
    }

    @Override
    public int getRequiredArguments()
    {
        return 3;
    }

    @Override
    public double doubleValue()
    {
        double value = this.getArg(0).doubleValue();
        return value >= this.getArg(1).doubleValue() && value <= this.getArg(2).doubleValue() ? 1D : 0D;
    }
}
