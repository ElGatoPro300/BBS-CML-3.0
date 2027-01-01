package mchorse.bbs_mod.forms.path;

import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3f;

/**
 * What a point of a path has at a keyframe: a transform, which the editors of transforms work with, and the two handles of the point. One without handles says
 * nothing of them, and the point has the ones of its form.
 */
public class PathPointTransform extends Transform
{
    private static final String BEFORE = "hb";
    private static final String AFTER = "ha";

    private final Vector3f before = new Vector3f();
    private final Vector3f after = new Vector3f();
    private boolean handled;

    public PathPointTransform()
    {}

    /** @param transform one of any kind, with handles or without them */
    public PathPointTransform(Transform transform)
    {
        this.copy(transform);
    }

    public boolean hasHandles()
    {
        return this.handled;
    }

    /** From the point, only to be read. */
    public Vector3f getHandle(PathHandles.Side side)
    {
        return side == PathHandles.Side.BEFORE ? this.before : this.after;
    }

    public void setHandles(Vector3f before, Vector3f after)
    {
        Vector3f other = new Vector3f(after);

        this.before.set(before);
        this.after.set(other);
        this.handled = true;
    }

    public void clearHandles()
    {
        this.before.set(0F);
        this.after.set(0F);
        this.handled = false;
    }

    public void copyHandles(PathPointTransform transform)
    {
        if (transform.handled)
        {
            this.setHandles(transform.before, transform.after);
        }
        else
        {
            this.clearHandles();
        }
    }

    public void swapHandles()
    {
        if (this.handled)
        {
            this.setHandles(new Vector3f(this.after), new Vector3f(this.before));
        }
    }

    public boolean hasSameHandles(PathPointTransform transform)
    {
        return this.handled == transform.handled && this.before.equals(transform.before) && this.after.equals(transform.after);
    }

    /** Whether all but the handles is the same. */
    public boolean hasSameBase(Transform transform)
    {
        return super.equals(transform);
    }

    @Override
    public void lerp(Transform transform, float a)
    {
        super.lerp(transform, a);

        if (transform instanceof PathPointTransform other && other.handled)
        {
            if (this.handled)
            {
                this.before.lerp(other.before, a);
                this.after.lerp(other.after, a);
            }
            else
            {
                this.copyHandles(other);
            }
        }
    }

    /** One side without handles does not take the other one to nothing: the ones there are stay. */
    @Override
    public void lerp(Transform preA, Transform a, Transform b, Transform postB, IInterp interp, float x)
    {
        super.lerp(preA, a, b, postB, interp, x);

        PathPointTransform from = getHandled(a, b);
        PathPointTransform to = getHandled(b, a);

        if (from == null)
        {
            this.clearHandles();

            return;
        }

        PathPointTransform before = getHandled(preA, from);
        PathPointTransform after = getHandled(postB, to);

        this.lerp(this.before, before.before, from.before, to.before, after.before, interp, x);
        this.lerp(this.after, before.after, from.after, to.after, after.after, interp, x);
        this.handled = true;
    }

    private static PathPointTransform getHandled(Transform first, Transform second)
    {
        return first instanceof PathPointTransform a && a.handled ? a : second instanceof PathPointTransform b && b.handled ? b : null;
    }

    @Override
    public void identity()
    {
        super.identity();
        this.clearHandles();
    }

    @Override
    public boolean equals(Object object)
    {
        return super.equals(object) && (object instanceof PathPointTransform transform ? this.hasSameHandles(transform) : !this.handled);
    }

    @Override
    public int contentHash()
    {
        return 31 * (31 * super.contentHash() + this.before.hashCode()) + this.after.hashCode();
    }

    @Override
    public Transform copy()
    {
        return new PathPointTransform(this);
    }

    /** One without handles of its own, as what is pasted, leaves the ones there are. */
    @Override
    public void copy(Transform transform)
    {
        super.copy(transform);

        if (transform instanceof PathPointTransform other)
        {
            this.copyHandles(other);
        }
    }

    @Override
    public void toData(MapType data)
    {
        super.toData(data);

        if (this.handled)
        {
            data.put(BEFORE, DataStorageUtils.vector3fToData(this.before));
            data.put(AFTER, DataStorageUtils.vector3fToData(this.after));
        }
    }

    @Override
    public void fromData(MapType data)
    {
        super.fromData(data);

        if (data.has(BEFORE, BaseType.TYPE_LIST) && data.has(AFTER, BaseType.TYPE_LIST))
        {
            this.setHandles(DataStorageUtils.vector3fFromData(data.getList(BEFORE)), DataStorageUtils.vector3fFromData(data.getList(AFTER)));
        }
    }
}
