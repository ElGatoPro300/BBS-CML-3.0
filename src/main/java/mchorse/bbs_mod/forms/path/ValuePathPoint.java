package mchorse.bbs_mod.forms.path;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueTransform;
import mchorse.bbs_mod.utils.pose.Transform;

/** One point of the path of a form, with a track of its own. Its id is the same wherever the point is in the list. */
public final class ValuePathPoint extends ValueGroup
{
    public final ValueTransform point = new ValueTransform(PathPointTracks.CHANNEL, new Transform());

    /** Only its handles are looked at. The track does not change them: they go with the point. */
    private final PathPoint handles = new PathPoint();

    public ValuePathPoint(String id, PathPoint point)
    {
        super(id);

        this.point.setDirect(point.transform.copy());
        this.handles.copyHandles(point);
        this.add(this.point);
    }

    /** The point as it is now, with what its track says. */
    public PathPoint get()
    {
        return this.create(this.point.get());
    }

    /** The point as the form has it. */
    public PathPoint getOriginal()
    {
        return this.create(this.point.getOriginalValue());
    }

    private PathPoint create(Transform transform)
    {
        PathPoint point = new PathPoint(transform);

        point.copyHandles(this.handles);

        return point;
    }

    /** Takes only the handles of a point. Who calls it tells the listeners. */
    public void setHandles(PathPoint point)
    {
        this.handles.copyHandles(point);
    }

    public HandleKind getHandles()
    {
        return this.handles.handles;
    }

    /** Whether it is now as a point. */
    boolean matches(PathPoint point)
    {
        return this.point.get().equals(point.transform) && this.handles.hasSameHandles(point);
    }

    @Override
    public BaseType toData()
    {
        return this.getOriginal().toData();
    }

    @Override
    public void fromData(BaseType data)
    {
        PathPoint point = PathPoint.fromData(data);

        this.point.setDirect(point.transform);
        this.handles.copyHandles(point);
    }
}
