package mchorse.bbs_mod.math.molang.functions;

import mchorse.bbs_mod.math.IExpression;
import mchorse.bbs_mod.math.MathBuilder;
import mchorse.bbs_mod.math.functions.NNFunction;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.easings.EasingArgs;
import mchorse.bbs_mod.utils.interps.easings.Easings;
import mchorse.bbs_mod.utils.interps.easings.IEasing;

/** Bedrock's three-argument easing functions, backed by the existing pure easing library. */
public class MolangEasing extends NNFunction
{
    private final EasingArgs easingArgs = new EasingArgs();
    private final IEasing easing;

    public MolangEasing(MathBuilder builder, IExpression[] expressions, String name) throws Exception
    {
        super(builder, expressions, name);
        this.easing = switch (name)
        {
            case "math.ease_out_cubic" -> Easings.out(Easings.CUBIC);
            case "math.ease_in_out_sine" -> Easings.inOut(Easings.SINE);
            case "math.ease_in_out_back" -> Easings.inOut(Easings.BACK);
            case "math.ease_in_expo" -> (args, x) -> x == 0D ? 0D : Math.pow(2D, 10D * x - 10D);
            default -> throw new IllegalArgumentException("Unsupported easing: " + name);
        };
        if (name.equals("math.ease_in_out_back"))
        {
            this.easingArgs.v1 = 1.70158D * (1.525D - 1D);
        }
    }

    @Override
    public int getRequiredArguments()
    {
        return 3;
    }

    @Override
    public double doubleValue()
    {
        double start = this.getArg(0).doubleValue();
        double end = this.getArg(1).doubleValue();
        double progress = MathUtils.clamp(this.getArg(2).doubleValue(), 0D, 1D);
        return start + (end - start) * this.easing.calculate(this.easingArgs, progress);
    }
}
