package mchorse.bbs_mod.forms.path;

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

    public static PathPoints of(PathPoint point)
    {
        PathPoints points = new PathPoints();

        points.points.add(point);

        return points;
    }

    /** With points of its own. */
    public PathPoints copy()
    {
        PathPoints points = new PathPoints();

        this.points.forEach((point) -> points.points.add(point.copy()));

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
        if (this.points.size() < MAX)
        {
            this.points.add(point);
        }
    }

    public void set(int index, PathPoint point)
    {
        this.points.set(index, point);
    }

    /** The point that goes after one: in the middle of it and the next one, or past the last one. */
    public PathPoint createAfter(int index, boolean closed)
    {
        PathPoint from = this.get(index);

        if (from == null)
        {
            return new PathPoint();
        }

        PathPoint point = from.copy();

        point.clearHandles();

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

        return point;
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
