package mchorse.bbs_mod.forms.path;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueTransform;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Transform;

/**
 * One point of the path of a form, with a track of its own. Its id is the same wherever the point is in the list. The place, the turn, the size and the handles
 * are in its keyframes; how the handles work is of the form, as it does not go little by little.
 */
public final class ValuePathPoint extends ValueGroup
{
    private static final String TURNED = "turned";

    public final ValueTransform point = new ValueTransform(PathPointTracks.CHANNEL, KeyframeFactories.PATH_POINT, new PathPointTransform());

    private HandleKind handles;
    /** Whether the path was turned around: the handles that are saved, also the ones of the keyframes, are then the other way. */
    private boolean turned;

    public ValuePathPoint(String id, PathPoint point)
    {
        super(id);

        this.point.setDirect(point.transform.copy());
        this.handles = point.handles;
        this.add(this.point);
    }

    /** The point as it is now, with what its track says. */
    public PathPoint get()
    {
        return this.at(this.point.get());
    }

    /** The point as the form has it. */
    public PathPoint getOriginal()
    {
        return this.at(this.point.getOriginalValue());
    }

    /** The point with what a keyframe says. What it does not say of the handles is as the form has it. */
    public PathPoint at(Transform transform)
    {
        PathPoint point = new PathPoint(transform);

        point.handles = this.handles;
        point.transform.copyHandles(this.getHandled(transform));

        if (this.turned)
        {
            point.transform.swapHandles();
        }

        return point;
    }

    /** What says the handles for a transform: itself, or the one of the form. */
    private PathPointTransform getHandled(Transform transform)
    {
        return transform instanceof PathPointTransform point && point.hasHandles() ? point : this.getStill();
    }

    private PathPointTransform getStill()
    {
        /* What puts a plain transform in the form knows nothing of handles */
        if (!(this.point.getOriginalValue() instanceof PathPointTransform))
        {
            this.point.setDirect(new PathPointTransform(this.point.getOriginalValue()));
        }

        return (PathPointTransform) this.point.getOriginalValue();
    }

    /** Takes only the handles of a point, and how they work. Who calls it tells the listeners. */
    public void setHandles(PathPoint point)
    {
        this.handles = point.handles;
        this.write(point, this.getStill());
    }

    /** Puts the handles of a point in the transform of a keyframe, and nothing else of it. */
    public void write(PathPoint point, PathPointTransform transform)
    {
        transform.copyHandles(point.transform);

        if (this.turned)
        {
            transform.swapHandles();
        }
    }

    /** Takes the handles of the same point of another form, as it has them. */
    public void copyHandles(ValuePathPoint point)
    {
        this.handles = point.handles;
        this.turned = point.turned;
        this.getStill().copyHandles(point.getStill());
    }

    public HandleKind getHandles()
    {
        return this.handles;
    }

    /** What was before the point is after it from now on. Its keyframes stay as they are. */
    void turn()
    {
        this.turned = !this.turned;
    }

    /** Whether it is now as a point, without making anything: it is asked for in every frame. */
    boolean matches(PathPoint point)
    {
        Transform now = this.point.get();

        if (this.handles != point.handles || !point.transform.hasSameBase(now))
        {
            return false;
        }

        PathPointTransform handled = this.getHandled(now);

        return handled.getHandle(PathHandles.Side.BEFORE).equals(point.getHandle(this.turned ? PathHandles.Side.AFTER : PathHandles.Side.BEFORE))
            && handled.getHandle(PathHandles.Side.AFTER).equals(point.getHandle(this.turned ? PathHandles.Side.BEFORE : PathHandles.Side.AFTER));
    }

    @Override
    public BaseType toData()
    {
        MapType data = this.getOriginal().toData();

        if (this.turned)
        {
            data.putBool(TURNED, true);
        }

        return data;
    }

    @Override
    public void fromData(BaseType data)
    {
        PathPoint point = PathPoint.fromData(data);

        this.turned = data instanceof MapType map && map.getBool(TURNED);
        this.point.setDirect(point.transform);
        this.setHandles(point);
    }
}
