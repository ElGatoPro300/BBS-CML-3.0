package mchorse.bbs_mod.forms.path;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.utils.interps.IInterp;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The points of a path in the order the curve goes through them. */
public final class PathPoints
{
    public static final int MIN = 2;
    public static final int MAX = 256;

    private final List<PathPoint> points = new ArrayList<>();

    /** What a new path has: a soft S that goes forward. */
    public static PathPoints createDefault()
    {
        PathPoints points = new PathPoints();

        points.points.add(new PathPoint(0F, 0F, 0F));
        points.points.add(new PathPoint(1.5F, 0F, 2F));
        points.points.add(new PathPoint(-1.5F, 0F, 4F));
        points.points.add(new PathPoint(0F, 0F, 6F));

        return points;
    }

    public List<PathPoint> getList()
    {
        return Collections.unmodifiableList(this.points);
    }

    public int size()
    {
        return this.points.size();
    }

    /** The point at an index, or null. */
    public PathPoint get(int index)
    {
        return index >= 0 && index < this.points.size() ? this.points.get(index) : null;
    }

    public void add(PathPoint point)
    {
        this.insert(this.points.size(), point);
    }

    public void insert(int index, PathPoint point)
    {
        if (this.points.size() < MAX)
        {
            this.points.add(Math.max(0, Math.min(this.points.size(), index)), point);
        }
    }

    /**
     * Puts a new point in the middle of a point and the next one, or past the last one.
     *
     * @return its index
     */
    public int insertAfter(int index, boolean closed)
    {
        PathPoint from = this.get(index);

        if (from == null)
        {
            this.add(new PathPoint());

            return this.points.size() - 1;
        }

        PathPoint point = from.copy();
        PathPoint next = this.get(closed ? (index + 1) % this.points.size() : index + 1);

        if (next != null)
        {
            point.getPlace().lerp(next.getPlace(), 0.5F);
            point.setTurn((from.getTurn() + next.getTurn()) / 2F);
            point.setSize((from.getSize() + next.getSize()) / 2F);
        }
        else
        {
            PathPoint before = this.get(index - 1);
            Vector3f step = before == null ? new Vector3f(0F, 0F, 2F) : new Vector3f(from.getPlace()).sub(before.getPlace());

            point.getPlace().add(step);
        }

        this.insert(index + 1, point);

        return Math.min(index + 1, this.points.size() - 1);
    }

    /** A path always keeps the two points that a curve needs. */
    public boolean remove(int index)
    {
        if (this.points.size() <= MIN || this.get(index) == null)
        {
            return false;
        }

        this.points.remove(index);

        return true;
    }

    public void reverse()
    {
        Collections.reverse(this.points);
    }

    float[][] toControl()
    {
        float[][] control = new float[this.points.size()][];

        for (int i = 0; i < control.length; i++)
        {
            control[i] = this.points.get(i).toControl();
        }

        return control;
    }

    /** Blends point by point. Between lists of different sizes there is no point to blend with, so it holds the first one. */
    public void lerp(PathPoints before, PathPoints from, PathPoints to, PathPoints after, IInterp interpolation, float x)
    {
        boolean same = from.size() == to.size();

        this.points.clear();

        for (int i = 0; i < from.size(); i++)
        {
            PathPoint point = from.points.get(i).copy();

            if (same)
            {
                point.lerp(before.size() == from.size() ? before.points.get(i) : from.points.get(i), from.points.get(i), to.points.get(i),
                    after.size() == to.size() ? after.points.get(i) : to.points.get(i), interpolation, x);
            }

            this.points.add(point);
        }
    }

    public PathPoints copy()
    {
        PathPoints copy = new PathPoints();

        for (PathPoint point : this.points)
        {
            copy.points.add(point.copy());
        }

        return copy;
    }

    public ListType toData()
    {
        ListType list = new ListType();

        for (PathPoint point : this.points)
        {
            list.add(point.toData());
        }

        return list;
    }

    public static PathPoints fromData(BaseType data)
    {
        PathPoints points = new PathPoints();

        if (data instanceof ListType list)
        {
            for (int i = 0; i < Math.min(MAX, list.size()); i++)
            {
                points.points.add(PathPoint.fromData(list.get(i)));
            }
        }

        while (points.size() < MIN)
        {
            points.points.add(new PathPoint(0F, 0F, points.size() * 2F));
        }

        return points;
    }

    @Override
    public boolean equals(Object object)
    {
        return object instanceof PathPoints other && this.points.equals(other.points);
    }

    @Override
    public int hashCode()
    {
        return this.points.hashCode();
    }
}
