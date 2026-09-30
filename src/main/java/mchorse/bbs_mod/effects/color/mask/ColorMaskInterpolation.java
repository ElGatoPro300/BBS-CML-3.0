package mchorse.bbs_mod.effects.color.mask;

import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.InterpContext;

/** Continuous channels preserve authored turns; enabled and shape switch at the next key. */
public final class ColorMaskInterpolation
{
    public static SpatialColorMask interpolate(SpatialColorMask pre, SpatialColorMask a,
        SpatialColorMask b, SpatialColorMask post, IInterp interpolation, float x)
    {
        SpatialColorMask discrete = x >= 1F ? b : a;
        InterpContext context = new InterpContext();

        return new SpatialColorMask(discrete.enabled(), discrete.shape(),
            vector(pre.position(), a.position(), b.position(), post.position(), interpolation, context, x),
            vector(pre.rotation(), a.rotation(), b.rotation(), post.rotation(), interpolation, context, x),
            vector(pre.size(), a.size(), b.size(), post.size(), interpolation, context, x),
            (float) interpolation.interpolate(context.set(pre.softness(), a.softness(), b.softness(), post.softness(), x)));
    }

    private static SpatialColorMask.Vector vector(SpatialColorMask.Vector pre, SpatialColorMask.Vector a,
        SpatialColorMask.Vector b, SpatialColorMask.Vector post, IInterp interpolation, InterpContext context, float x)
    {
        return new SpatialColorMask.Vector(
            (float) interpolation.interpolate(context.set(pre.x(), a.x(), b.x(), post.x(), x)),
            (float) interpolation.interpolate(context.set(pre.y(), a.y(), b.y(), post.y(), x)),
            (float) interpolation.interpolate(context.set(pre.z(), a.z(), b.z(), post.z(), x)));
    }

    private ColorMaskInterpolation()
    {}
}
