package mchorse.bbs_mod.utils.interps.types;

import mchorse.bbs_mod.utils.interps.InterpContext;
import mchorse.bbs_mod.utils.interps.SplineMath;

/** Stateless spline dispatch shared by keyframe and animation registries. */
public final class SplineInterp extends BaseInterp
{
    public SplineInterp(String key, int keybind)
    {
        super(key, keybind);
    }

    @Override
    public double interpolate(InterpContext context)
    {
        return switch (this.key)
        {
            case "akima" -> SplineMath.akima(context, false);
            case "makima" -> SplineMath.akima(context, true);
            case "tcb" -> SplineMath.tcb(context);
            case "nurbs" -> SplineMath.nurbs(context);
            case "monotone" -> SplineMath.monotone(context);
            default -> throw new IllegalStateException(this.key);
        };
    }
}
