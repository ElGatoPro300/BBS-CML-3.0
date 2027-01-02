package mchorse.bbs_mod.forms.path;

import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The points of a path with what their tracks say, for what changes their handles: how they work is of the form and where they are is of each keyframe, so
 * a change of the first one has to leave the second one right in all of them.
 */
public final class PathPointKeys
{
    private final PathForm form;
    /** Where the path is in the form that the tracks are of. */
    private final String path;
    private final FormProperties properties;

    public PathPointKeys(PathForm form, String path, FormProperties properties)
    {
        this.form = form;
        this.path = path;
        this.properties = properties;
    }

    /** The track of a point, or null when it has no keyframes. */
    @SuppressWarnings("unchecked")
    private KeyframeChannel<Transform> getChannel(String point)
    {
        String track = PathPointTracks.getTrack(this.path, point);
        KeyframeChannel<?> channel = this.properties.properties.get(track);

        if (channel == null || channel.isEmpty())
        {
            return null;
        }

        /* One of before the handles takes the type it has now */
        channel = this.properties.getOrCreate(FormUtils.getRoot(this.form), track);

        return channel != null && !channel.isEmpty() && channel.get(0).getValue() instanceof PathPointTransform ? (KeyframeChannel<Transform>) channel : null;
    }

    /** Where the points are at a tick. The form of a replay has none of what its tracks say. */
    public PathPoints getPlaces(float tick)
    {
        PathPoints points = new PathPoints();

        for (ValuePathPoint value : this.form.points.getList())
        {
            KeyframeChannel<Transform> channel = this.getChannel(value.getId());

            points.add(channel == null ? value.getOriginal() : value.at(channel.interpolate(tick)));
        }

        return points;
    }

    /** Where a handle of a point is in a keyframe, from the point. */
    public Vector3f getHandle(ValuePathPoint value, Keyframe<Transform> keyframe, PathHandles.Side side)
    {
        /* Only the ones that are worked out need the points next to it */
        return value.getHandles().isDerived()
            ? PathHandles.get(this.getPlaces(keyframe.getTick()), this.form.points.indexOf(value.getId()), this.form.closed.get(), side)
            : PathHandles.get(PathPoints.of(value.at(keyframe.getValue())), 0, false, side);
    }

    /**
     * Moves a handle of a point that is aligned or free in some of its keyframes, all of them as much.
     *
     * @param shown the one that the place is of
     */
    public void moveHandle(ValuePathPoint value, PathHandles.Side side, Keyframe<Transform> shown, List<Keyframe<Transform>> others, Vector3f place)
    {
        KeyframeChannel<Transform> channel = this.getChannel(value.getId());

        if (channel == null)
        {
            return;
        }

        /* The ones that say nothing of the handles have the ones of the form, and they would jump from the ones that do */
        for (Keyframe<Transform> keyframe : channel.getKeyframes())
        {
            if (keyframe.getValue() instanceof PathPointTransform transform && !transform.hasHandles())
            {
                write(value, keyframe, value.at(transform));
            }
        }

        Vector3f moved = new Vector3f(place).sub(this.getHandle(value, shown, side));

        for (Keyframe<Transform> keyframe : channel.getKeyframes())
        {
            /* Two of them can be equal, so they are told apart by identity */
            if (keyframe == shown || others.stream().anyMatch((other) -> other == keyframe))
            {
                PathPoints points = PathPoints.of(value.at(keyframe.getValue()));

                PathHandles.move(points, 0, false, side, this.getHandle(value, keyframe, side).add(moved));
                write(value, keyframe, points.get(0));
            }
        }
    }

    private static void write(ValuePathPoint value, Keyframe<Transform> keyframe, PathPoint point)
    {
        if (keyframe.getValue() instanceof PathPointTransform transform)
        {
            keyframe.preNotify();
            value.write(point, transform);
            keyframe.postNotify();
        }
    }

    /**
     * Works out a change of the handles at the cursor and at each keyframe of the points that it changes, before anything is changed.
     *
     * @param tick where the cursor is, which is what the form takes
     * @param edit is called many times, the first one with the points at the cursor
     * @return what makes the change
     */
    public Runnable prepare(float tick, Consumer<PathPoints> edit)
    {
        List<Runnable> writes = new ArrayList<>();
        PathPoints before = this.getPlaces(tick);
        PathPoints after = before.copy();
        List<ValuePathPoint> values = new ArrayList<>(this.form.points.getList());

        edit.accept(after);

        for (int i = 0; i < values.size(); i++)
        {
            if (before.get(i).equals(after.get(i)))
            {
                continue;
            }

            int index = i;
            ValuePathPoint value = values.get(i);
            KeyframeChannel<Transform> channel = this.getChannel(value.getId());
            List<PathPoint> places = new ArrayList<>();

            for (int j = 0; channel != null && j < channel.getKeyframes().size(); j++)
            {
                PathPoints there = this.getPlaces(channel.get(j).getTick());

                there.set(index, value.at(channel.get(j).getValue()));
                edit.accept(there);
                places.add(there.get(index));
            }

            writes.add(() ->
            {
                value.setHandles(after.get(index));

                if (channel != null)
                {
                    BaseValue.edit(channel, IValueListener.FLAG_UNMERGEABLE, (c) ->
                    {
                        for (int j = 0; j < places.size(); j++)
                        {
                            value.write(places.get(j), (PathPointTransform) channel.get(j).getValue());
                        }
                    });
                }
            });
        }

        return () -> writes.forEach(Runnable::run);
    }
}
