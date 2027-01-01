package mchorse.bbs_mod.forms.path;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3f;

/** A point of a path: its place, in blocks from the path, how much it turns what goes along and how big it makes it. */
public final class PathPoint
{
    /** The same values as a transform, for the editors of transforms: the place, the turn around Z and an even scale. */
    public final Transform transform = new Transform();
    /** How its handles work, which only a Bezier path looks at. */
    public HandleKind handles = HandleKind.AUTOMATIC;

    /** From the point. They mean something only when the kind does not work them out ({@link PathHandles#get}). */
    private final Vector3f before = new Vector3f();
    private final Vector3f after = new Vector3f();

    /**
     * The size that a change of some axes asks for. The axes it leaves can come as they are now, or as they were when the gesture
     * started, so the one that was changed is the one that is neither.
     */
    public static double getEvenSize(double start, double now, double x, double y, double z)
    {
        double result = x;
        double most = 0D;

        for (double value : new double[] {x, y, z})
        {
            double change = Math.min(Math.abs(value - start), Math.abs(value - now));

            if (change > most)
            {
                most = change;
                result = value;
            }
        }

        /* The same as the last time: some come as they were at the start, and the others are the changed ones */
        if (most == 0D && (x != y || y != z))
        {
            result = now;
        }

        return Math.max(0D, result);
    }

    public PathPoint()
    {}

    public PathPoint(Transform transform)
    {
        this.transform.copy(transform);
    }

    public PathPoint(float x, float y, float z)
    {
        this.transform.translate.set(x, y, z);
    }

    public Vector3f getPlace()
    {
        return this.transform.translate;
    }

    /** Around the curve, in degrees. */
    public float getTurn()
    {
        return (float) Math.toDegrees(this.transform.rotate.z);
    }

    public void setTurn(float degrees)
    {
        this.transform.rotate.set(0F, 0F, (float) Math.toRadians(degrees));
    }

    public float getSize()
    {
        return this.transform.scale.x;
    }

    public void setSize(float size)
    {
        this.transform.scale.set(size);
    }

    /** What is saved of a handle, which can be changed. */
    public Vector3f getHandle(PathHandles.Side side)
    {
        return side == PathHandles.Side.BEFORE ? this.before : this.after;
    }

    public void clearHandles()
    {
        this.handles = HandleKind.AUTOMATIC;
        this.before.set(0F);
        this.after.set(0F);
    }

    public void copyHandles(PathPoint point)
    {
        this.handles = point.handles;
        this.before.set(point.before);
        this.after.set(point.after);
    }

    public boolean hasSameHandles(PathPoint point)
    {
        return this.handles == point.handles && this.before.equals(point.before) && this.after.equals(point.after);
    }

    /** With the two handles changed, as the path is turned around. */
    public void swapHandles()
    {
        Vector3f before = new Vector3f(this.before);

        this.before.set(this.after);
        this.after.set(before);
    }

    float[] toControl()
    {
        Vector3f place = this.getPlace();

        return PathCurve.createPoint(place.x, place.y, place.z, this.getTurn(), this.getSize());
    }

    public PathPoint copy()
    {
        PathPoint point = new PathPoint();

        point.transform.copy(this.transform);
        point.copyHandles(this);

        return point;
    }

    public MapType toData()
    {
        MapType data = new MapType();
        Vector3f place = this.getPlace();

        data.putFloat("x", place.x);
        data.putFloat("y", place.y);
        data.putFloat("z", place.z);

        if (this.getTurn() != 0F)
        {
            data.putFloat("turn", this.getTurn());
        }

        if (this.getSize() != 1F)
        {
            data.putFloat("size", this.getSize());
        }

        if (this.handles != HandleKind.AUTOMATIC)
        {
            data.putString("handles", this.handles.id);
        }

        if (!this.handles.isDerived())
        {
            data.put("before", write(this.before));
            data.put("after", write(this.after));
        }

        return data;
    }

    public static PathPoint fromData(BaseType data)
    {
        PathPoint point = new PathPoint();

        if (data instanceof MapType map)
        {
            point.getPlace().set(map.getFloat("x"), map.getFloat("y"), map.getFloat("z"));
            point.setTurn(map.getFloat("turn"));
            point.setSize(map.getFloat("size", 1F));
            point.handles = HandleKind.of(map.getString("handles"));

            if (!point.handles.isDerived())
            {
                read(map.getList("before"), point.before);
                read(map.getList("after"), point.after);
            }
        }

        return point;
    }

    private static ListType write(Vector3f vector)
    {
        ListType list = new ListType();

        list.addFloat(vector.x);
        list.addFloat(vector.y);
        list.addFloat(vector.z);

        return list;
    }

    private static void read(ListType list, Vector3f vector)
    {
        vector.set(list.getFloat(0), list.getFloat(1), list.getFloat(2));
    }

    @Override
    public boolean equals(Object object)
    {
        return object instanceof PathPoint point && this.transform.equals(point.transform) && this.hasSameHandles(point);
    }

    @Override
    public int hashCode()
    {
        return this.getPlace().hashCode();
    }
}
