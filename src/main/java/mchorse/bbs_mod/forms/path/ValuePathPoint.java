package mchorse.bbs_mod.forms.path;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueTransform;
import mchorse.bbs_mod.utils.pose.Transform;

/** One point of the path of a form, with a track of its own. Its id is the same wherever the point is in the list. */
public final class ValuePathPoint extends ValueGroup
{
    public final ValueTransform point = new ValueTransform(PathPointTracks.CHANNEL, new Transform());

    public ValuePathPoint(String id, PathPoint point)
    {
        super(id);

        this.point.setDirect(point.transform.copy());
        this.add(this.point);
    }

    /** The point as it is now, with what its track says. */
    public PathPoint get()
    {
        return new PathPoint(this.point.get());
    }

    @Override
    public BaseType toData()
    {
        return new PathPoint(this.point.getOriginalValue()).toData();
    }

    @Override
    public void fromData(BaseType data)
    {
        this.point.setDirect(PathPoint.fromData(data).transform);
    }
}
