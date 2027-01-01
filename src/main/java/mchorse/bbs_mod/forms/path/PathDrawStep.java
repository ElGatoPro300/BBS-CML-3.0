package mchorse.bbs_mod.forms.path;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * What a click does while a path is being drawn. What is shown under the pointer and what the click does come from the same step.
 *
 * @param index the point it is about, or where the new one goes
 * @param mark  where a point goes in the curve, as in {@link PathHit}
 */
public record PathDrawStep(Kind kind, int index, float mark)
{
    public enum Kind
    {
        NONE,
        /** The points of a new form go away, and the path starts at the pointer. */
        START,
        /** The path only has its start: this is its other end. */
        END,
        /** A point more at one of the ends. */
        ADD,
        /** A point in the middle of the curve. */
        INSERT,
        PICK,
        REMOVE,
        CLOSE
    }

    private static final PathDrawStep NONE = new PathDrawStep(Kind.NONE, -1, 0F);

    /**
     * @param hit    what is under the pointer, or null
     * @param fresh  whether the points are the ones of a new form
     * @param picked the index of the point that is picked, from which the path goes on
     * @param change whether the key to insert and to remove is held
     */
    public static PathDrawStep get(PathPoints points, boolean closed, boolean fresh, int picked, PathHit hit, boolean change)
    {
        int last = points.size() - 1;
        boolean started = isStarted(points);
        boolean room = points.size() < PathPoints.MAX;

        if (change)
        {
            if (hit == null || started)
            {
                return NONE;
            }

            if (hit.isPoint())
            {
                return points.size() > PathPoints.MIN ? of(Kind.REMOVE, hit.point()) : NONE;
            }

            /* Between the last point and the first one, it goes after the last one */
            float mark = hit.mark() < 0F ? hit.mark() + points.size() : hit.mark();

            return room ? new PathDrawStep(Kind.INSERT, Math.min(closed ? points.size() : last, (int) Math.floor(mark) + 1), mark) : NONE;
        }

        if (hit != null && hit.isPoint())
        {
            boolean ends = hit.point() == 0 && picked == last || hit.point() == last && picked == 0;

            return ends && !closed && points.size() > PathPoints.MIN ? of(Kind.CLOSE, hit.point()) : of(Kind.PICK, hit.point());
        }

        /* A closed path has no ends */
        if (closed || !room)
        {
            return NONE;
        }

        return fresh ? of(Kind.START, 0) : started ? of(Kind.END, 1) : of(Kind.ADD, picked == 0 ? 0 : points.size());
    }

    private static PathDrawStep of(Kind kind, int index)
    {
        return new PathDrawStep(kind, index, index);
    }

    /** A path always has two points, so one with a single click has both in the same place. */
    public static boolean isStarted(PathPoints points)
    {
        return points.size() == PathPoints.MIN && points.get(0).getPlace().equals(points.get(1).getPlace());
    }

    /** Whether a click puts a point where the pointer is. */
    public boolean isNew()
    {
        return this.kind == Kind.START || this.kind == Kind.END || this.kind == Kind.ADD;
    }

    /** The point the path goes on from, which says how far the new one is. */
    public int getFrom()
    {
        return this.kind == Kind.ADD && this.index > 0 ? this.index - 1 : 0;
    }

    /** The point to put at a place, with the turn and the size of the ones next to it. */
    private PathPoint create(PathPoints points, Vector3f place)
    {
        PathPoint point = (this.kind == Kind.START ? new PathPoint() : points.get(this.kind == Kind.INSERT ? this.index - 1 : this.getFrom())).copy();

        if (this.kind == Kind.INSERT)
        {
            PathPoint next = points.get(this.index % points.size());
            float amount = this.mark - (this.index - 1);

            point.setTurn(point.getTurn() + (next.getTurn() - point.getTurn()) * amount);
            point.setSize(point.getSize() + (next.getSize() - point.getSize()) * amount);
        }

        point.getPlace().set(place);
        point.clearHandles();

        return point;
    }

    /** The points as they would be with a new one, to show the curve before it is there. */
    public PathPoints preview(PathPoints points, Vector3f place)
    {
        List<PathPoint> list = new ArrayList<>(points.getList());
        PathPoints result = new PathPoints();
        PathPoint point = this.create(points, place);

        if (this.kind == Kind.START)
        {
            list = List.of(point, point);
        }
        else if (this.kind == Kind.END)
        {
            list.set(1, point);
        }
        else
        {
            list.add(this.index, point);
        }

        list.forEach(result::add);

        return result;
    }

    /**
     * Changes the points of a form. Who calls it tells the listeners.
     *
     * @param place where the pointer is, for the ones that put a point
     * @param shape what the curve is, as one with handles stays as it is with a point more in the middle
     * @return the id of the point that is picked then, or null when nothing changed
     */
    public String apply(ValuePathPoints value, Vector3f place, PathCurveKind shape, boolean closed)
    {
        PathPoints points = value.getOriginal();
        List<ValuePathPoint> list = value.getList();

        switch (this.kind)
        {
            case START:
                return value.start(this.create(points, place));

            case END:
                list.get(1).point.setDirect(this.create(points, place).transform);

                return list.get(1).getId();

            case ADD:
            case INSERT:
                return this.kind == Kind.INSERT && shape == PathCurveKind.BEZIER
                    ? value.split(this.index - 1, this.mark - (this.index - 1), closed)
                    : value.insert(this.index, this.create(points, place));

            case REMOVE:
                return value.remove(list.get(this.index).getId()) ? list.get(this.index == 0 ? 1 : this.index - 1).getId() : null;

            default:
                return null;
        }
    }
}
