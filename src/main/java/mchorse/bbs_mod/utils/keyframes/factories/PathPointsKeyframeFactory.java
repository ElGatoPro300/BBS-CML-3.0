package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.forms.path.PathPoints;
import mchorse.bbs_mod.utils.interps.IInterp;

/** All the points of a path in one keyframe. */
public class PathPointsKeyframeFactory implements IKeyframeFactory<PathPoints>
{
    @Override
    public PathPoints fromData(BaseType data)
    {
        return PathPoints.fromData(data);
    }

    @Override
    public BaseType toData(PathPoints value)
    {
        return value.toData();
    }

    @Override
    public PathPoints createEmpty()
    {
        return PathPoints.createDefault();
    }

    @Override
    public PathPoints copy(PathPoints value)
    {
        return value.copy();
    }

    @Override
    public PathPoints interpolate(PathPoints preA, PathPoints a, PathPoints b, PathPoints postB, IInterp interpolation, float x)
    {
        /* A form keeps it for the frame, and there can be many paths */
        PathPoints points = new PathPoints();

        points.lerp(preA, a, b, postB, interpolation, x);

        return points;
    }
}
