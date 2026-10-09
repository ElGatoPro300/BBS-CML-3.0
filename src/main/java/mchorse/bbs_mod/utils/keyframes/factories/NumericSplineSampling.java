package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.InterpContext;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.interps.SplineMath;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/** Keyframe metadata is resolved once for every numeric factory. */
public final class NumericSplineSampling
{
    public static double sample(Keyframe<? extends Number> pre, Keyframe<? extends Number> a,
        Keyframe<? extends Number> b, Keyframe<? extends Number> post, IInterp interpolation, float x)
    {
        InterpContext context = new InterpContext().set(pre.getValue().doubleValue(), a.getValue().doubleValue(),
            b.getValue().doubleValue(), post.getValue().doubleValue(), x)
            .setBoundary(interpolation.has(Interpolations.NURBS) && pre == a,
                interpolation.has(Interpolations.NURBS) && post == b).weights(weight(pre), 1D, weight(b), weight(post));

        return interpolation.interpolate(context);
    }

    private static double weight(Keyframe<?> keyframe)
    {
        return keyframe.getInterpolation().has(Interpolations.NURBS)
            ? SplineMath.weight(keyframe.getInterpolation().getV1()) : 1D;
    }

    private NumericSplineSampling()
    {}
}
