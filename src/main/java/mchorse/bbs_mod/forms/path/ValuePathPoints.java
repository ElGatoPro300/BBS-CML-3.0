package mchorse.bbs_mod.forms.path;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.utils.IDynamicTrackContainer;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.base.BaseValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueGroup;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The points of the path of a form, in the order the curve goes through them. Each one has a track of its own, which knows it by its id: to
 * put another point before it, or to turn the path around, does not change what moves it.
 */
public final class ValuePathPoints extends ValueGroup implements IDynamicTrackContainer
{
    private static final String ID = "id";
    private static final String PREFIX = "p";
    /** With more points than this, the timeline lists only the tracks in use. */
    private static final int MANY = 16;

    /** The point whose track is listed without keyframes; of the interface, not saved. */
    private String listed = "";

    public ValuePathPoints(String id)
    {
        super(id);

        this.replace(PathPoints.createDefault());
    }

    public List<ValuePathPoint> getList()
    {
        List<ValuePathPoint> list = new ArrayList<>();

        for (BaseValue value : this.getAll())
        {
            if (value instanceof ValuePathPoint point)
            {
                list.add(point);
            }
        }

        return list;
    }

    /** The point with that id, or null. */
    public ValuePathPoint getPoint(String id)
    {
        return this.get(id) instanceof ValuePathPoint point ? point : null;
    }

    /** The point whose track the timeline lists although it has no keyframes, when it does not list all: the one that was asked for, or the first one. */
    public ValuePathPoint getListed()
    {
        ValuePathPoint point = this.getPoint(this.listed);

        return point == null ? this.getList().get(0) : point;
    }

    public void setListed(String id)
    {
        this.listed = id;
    }

    /** The place of a point in the curve, or -1. */
    public int indexOf(String id)
    {
        List<ValuePathPoint> list = this.getList();

        for (int i = 0; i < list.size(); i++)
        {
            if (list.get(i).getId().equals(id))
            {
                return i;
            }
        }

        return -1;
    }

    /** The points as they are now, with what their tracks say. */
    public PathPoints get()
    {
        PathPoints points = new PathPoints();

        for (ValuePathPoint point : this.getList())
        {
            points.add(point.get());
        }

        return points;
    }

    /** The points of the form, without what their tracks say. */
    public PathPoints getOriginal()
    {
        PathPoints points = new PathPoints();

        for (ValuePathPoint point : this.getList())
        {
            points.add(point.getOriginal());
        }

        return points;
    }

    /** Whether the points are now as those. */
    public boolean matches(PathPoints points)
    {
        List<ValuePathPoint> list = this.getList();

        if (points == null || points.size() != list.size())
        {
            return false;
        }

        for (int i = 0; i < list.size(); i++)
        {
            if (!list.get(i).matches(points.get(i)))
            {
                return false;
            }
        }

        return true;
    }

    /** Puts other points in the place of all of them. With as many as there were, each one is still the same point. */
    public void set(PathPoints points)
    {
        this.preNotify();
        this.replace(points);
        this.postNotify();
    }

    private void replace(PathPoints points)
    {
        List<ValuePathPoint> list = this.getList();
        boolean same = list.size() == points.size();

        if (!same)
        {
            this.removeAll();
        }

        for (int i = 0; i < points.size(); i++)
        {
            if (same)
            {
                list.get(i).point.setDirect(points.get(i).transform.copy());
                list.get(i).setHandles(points.get(i));
            }
            else
            {
                this.add(new ValuePathPoint(PREFIX + (i + 1), points.get(i)));
            }
        }
    }

    /**
     * Puts a point at a place of the list. Who calls it tells the listeners.
     *
     * @return its id, or null when there is no room for more
     */
    public String insert(int index, PathPoint point)
    {
        List<ValuePathPoint> list = this.getList();

        if (list.size() >= PathPoints.MAX)
        {
            return null;
        }

        ValuePathPoint added = new ValuePathPoint(getFreeId(this.getIds()), point);

        list.add(Math.max(0, Math.min(list.size(), index)), added);
        this.arrange(list);

        return added.getId();
    }

    /** Changes the handles of the points, and nothing else of them. Who calls it tells the listeners. */
    public void editHandles(Consumer<PathPoints> edit)
    {
        List<ValuePathPoint> list = this.getList();
        PathPoints points = this.getOriginal();

        edit.accept(points);

        for (int i = 0; i < list.size(); i++)
        {
            list.get(i).setHandles(points.get(i));
        }
    }

    /**
     * Puts a point in the middle of a Bezier curve, which stays as it is. Who calls it tells the listeners.
     *
     * @param index the point the piece starts at
     * @param x     where in the piece, from 0 to 1
     * @return its id, or null when there is no room for more
     */
    public String split(int index, float x, boolean closed)
    {
        if (this.getAll().size() >= PathPoints.MAX)
        {
            return null;
        }

        PathPoint[] added = new PathPoint[1];

        this.editHandles((points) -> added[0] = PathHandles.split(points, index, x, closed));

        return this.insert(index + 1, added[0]);
    }

    /**
     * Starts the path again from a point. Its two points are there until the other end is known. Who calls it tells the listeners.
     *
     * @return the id of the one that becomes the other end
     */
    public String start(PathPoint point)
    {
        PathPoints points = new PathPoints();

        points.add(point.copy());
        points.add(point.copy());
        this.replace(points);

        return this.getList().get(1).getId();
    }

    /** A path always keeps the two points that a curve needs. Who calls it tells the listeners. */
    public boolean remove(String id)
    {
        ValuePathPoint point = this.getPoint(id);

        if (point == null || this.getAll().size() <= PathPoints.MIN)
        {
            return false;
        }

        this.remove(point);

        return true;
    }

    /** Turns the path around: each point is still where it was. Who calls it tells the listeners. */
    public void reverse()
    {
        List<ValuePathPoint> list = new ArrayList<>();

        for (ValuePathPoint point : this.getList())
        {
            PathPoint turned = point.getOriginal();

            turned.swapHandles();
            point.setHandles(turned);
            list.add(0, point);
        }

        this.arrange(list);
    }

    private void arrange(List<ValuePathPoint> list)
    {
        this.removeAll();
        list.forEach(this::add);
    }

    private Set<String> getIds()
    {
        Set<String> ids = new HashSet<>();

        this.getAll().forEach((point) -> ids.add(point.getId()));

        return ids;
    }

    private static String getFreeId(Set<String> used)
    {
        int number = 1;

        while (used.contains(PREFIX + number))
        {
            number += 1;
        }

        return PREFIX + number;
    }

    @Override
    public List<String> getTrackPaths()
    {
        List<String> paths = new ArrayList<>();

        for (ValuePathPoint point : this.getList())
        {
            paths.add(point.getId() + "/" + PathPointTracks.CHANNEL);
        }

        return paths;
    }

    @Override
    public boolean isPaged()
    {
        return this.getAll().size() > MANY;
    }

    @Override
    public List<String> getTrackPaths(Predicate<String> hasKeys)
    {
        List<String> paths = this.getTrackPaths();

        if (this.isPaged())
        {
            String listed = this.getListed().getId() + "/" + PathPointTracks.CHANNEL;

            paths.removeIf((path) -> !path.equals(listed) && !hasKeys.test(path));
        }

        return paths;
    }

    @Override
    public BaseValueBasic<?> findTrack(String entry, String channel)
    {
        ValuePathPoint point = this.getPoint(entry);

        return point != null && channel.equals(PathPointTracks.CHANNEL) ? point.point : null;
    }

    /** A list and not a map, which would lose the order. */
    @Override
    public BaseType toData()
    {
        ListType list = new ListType();

        for (ValuePathPoint point : this.getList())
        {
            MapType data = point.toData().asMap();

            data.putString(ID, point.getId());
            list.add(data);
        }

        return list;
    }

    /** The points that stay are the same objects, so who edits one goes on with it after an undo. */
    @Override
    public void fromData(BaseType data)
    {
        List<ValuePathPoint> list = new ArrayList<>();
        Set<String> used = new HashSet<>();

        if (data instanceof ListType saved)
        {
            for (BaseType element : saved)
            {
                if (element instanceof MapType map)
                {
                    used.add(map.getString(ID));
                }
            }

            Set<String> read = new HashSet<>();

            for (int i = 0; i < Math.min(PathPoints.MAX, saved.size()); i++)
            {
                String id = saved.get(i) instanceof MapType map ? map.getString(ID) : "";

                /* The first paths were saved without ids */
                if (id.isEmpty() || !read.add(id))
                {
                    id = getFreeId(used);
                    used.add(id);
                    read.add(id);
                }

                ValuePathPoint point = this.getPoint(id);

                if (point == null)
                {
                    point = new ValuePathPoint(id, new PathPoint());
                }

                point.fromData(saved.get(i));
                list.add(point);
            }
        }

        while (list.size() < PathPoints.MIN)
        {
            String id = getFreeId(used);

            used.add(id);
            list.add(new ValuePathPoint(id, new PathPoint(0F, 0F, list.size() * 2F)));
        }

        this.arrange(list);
    }

    @Override
    public void copy(BaseValueGroup group)
    {
        if (group instanceof ValuePathPoints points)
        {
            this.fromData(points.toData());
        }
        else
        {
            super.copy(group);
        }
    }

    @Override
    public void reset()
    {
        this.preNotify();
        this.removeAll();
        this.replace(PathPoints.createDefault());
        this.postNotify();
    }

    @Override
    public boolean isDefault()
    {
        return this.toData().equals(new ValuePathPoints(this.getId()).toData());
    }

    /** The order counts too, which a map would not look at. */
    @Override
    public boolean equals(Object object)
    {
        return this == object || object instanceof ValuePathPoints points && this.toData().equals(points.toData());
    }
}
