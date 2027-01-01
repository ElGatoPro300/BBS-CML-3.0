package mchorse.bbs_mod.ui.film.path;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.HandleKind;
import mchorse.bbs_mod.forms.path.PathCurveKind;
import mchorse.bbs_mod.forms.path.PathHandles;
import mchorse.bbs_mod.forms.path.PathPoint;
import mchorse.bbs_mod.forms.path.PathPointKeys;
import mchorse.bbs_mod.forms.path.PathPointTracks;
import mchorse.bbs_mod.forms.path.PathPoints;
import mchorse.bbs_mod.forms.path.ValuePathPoint;
import mchorse.bbs_mod.forms.path.ValuePathPoints;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.film.ICursor;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.PathPointPicker;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditorUtils;
import mchorse.bbs_mod.ui.forms.editors.UIFormEditor;
import mchorse.bbs_mod.ui.forms.editors.states.keyframes.UIAnimationStateKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * The points of a path as a timeline edits them, the one of a film or the one of an animation state. Which points there are is of the form and
 * where they are is of their tracks, so when a point comes or goes the timeline lists its tracks again.
 */
public final class PathTimeline
{
    /** One of the two is null. */
    private final UIFilmPanel film;
    private final UIFormEditor states;
    /** Where the path is in the form that the timeline is of. */
    private final String path;

    /** @return null when the timeline is none of those two */
    public static PathTimeline of(UIKeyframes view, Form form)
    {
        UIFilmPanel film = view.getParent(UIFilmPanel.class);
        UIFormEditor states = view instanceof UIAnimationStateKeyframes keyframes ? keyframes.editor : null;

        return form == null || film == null && states == null ? null : new PathTimeline(states == null ? film : null, states, FormUtils.getPath(form));
    }

    /** The path that is there in the form of the replay that is edited. */
    public static PathTimeline of(UIFilmPanel film, String path)
    {
        return new PathTimeline(film, null, path);
    }

    private PathTimeline(UIFilmPanel film, UIFormEditor states, String path)
    {
        this.film = film;
        this.states = states;
        this.path = path;
    }

    /** The one there is now: it is made again when the tracks are listed again. */
    public UIKeyframeEditor getEditor()
    {
        return this.film == null ? this.states.statesKeyframes.keyframeEditor : this.film.replayEditor.keyframeEditor;
    }

    private ICursor getCursor()
    {
        return this.film == null ? this.states : this.film;
    }

    /** The path as it is now: an undo makes the forms of a film again. */
    private PathForm getForm()
    {
        Replay replay = this.film == null ? null : this.film.replayEditor.getReplay();
        Form root = this.film == null ? this.states.form : replay == null ? null : replay.form.get();
        Form form = root == null || this.path.isEmpty() ? root : FormUtils.getForm(root, this.path);

        return form instanceof PathForm pathForm && FormUtils.getPath(form).equals(this.path) ? pathForm : null;
    }

    /** The tick of the keyframes that the cursor is at. */
    private float getTick()
    {
        int cursor = this.getCursor().getCursor();

        return this.film == null ? cursor : this.film.replayEditor.getReplay().getTick(cursor);
    }

    private PathPointKeys getKeys(PathForm form)
    {
        return new PathPointKeys(form, this.path, this.film == null ? this.states.statesKeyframes.getState().properties : this.film.replayEditor.getReplay().properties);
    }

    /** Where a handle of a point is in a keyframe, from the point. */
    public Vector3f getHandle(String point, Keyframe<Transform> keyframe, PathHandles.Side side)
    {
        PathForm form = this.getForm();
        ValuePathPoint value = form == null ? null : form.points.getPoint(point);

        return value == null ? new Vector3f() : this.getKeys(form).getHandle(value, keyframe, side);
    }

    /** Gives a point another kind of handles, which is the one of all its keyframes. They stay where they are in each one, when the kind lets them. */
    public void setHandles(String point, HandleKind kind)
    {
        PathForm form = this.getForm();
        int index = form == null ? -1 : form.points.indexOf(point);

        if (index < 0)
        {
            return;
        }

        Runnable write = this.getKeys(form).prepare(this.getTick(), (points) -> PathHandles.change(points, index, form.closed.get(), kind));

        this.editForm(form, write);
        this.updateActor(form);
    }

    /**
     * Makes the handles of a point ones that can be moved, when they are worked out. They stay where they are.
     *
     * @return whether they were
     */
    public boolean giveHandles(String point)
    {
        PathForm form = this.getForm();
        ValuePathPoint value = form == null ? null : form.points.getPoint(point);
        boolean derived = value != null && value.getHandles().isDerived();

        if (derived)
        {
            this.setHandles(point, value.getHandles().toMoved());
        }

        return derived;
    }

    /**
     * Moves a handle of a point in some of its keyframes, all of them as much.
     *
     * @param shown the one that the place is of
     */
    public void moveHandle(String point, PathHandles.Side side, Keyframe<Transform> shown, List<Keyframe<Transform>> others, Vector3f place)
    {
        PathForm form = this.getForm();
        ValuePathPoint value = form == null ? null : form.points.getPoint(point);

        if (value == null)
        {
            return;
        }

        this.giveHandles(point);
        this.getKeys(form).moveHandle(value, side, shown, others, place);
    }

    /** Changes the form in one undo step. The values inside of the form of a replay tell nobody: the one that has the form does. */
    private void editForm(PathForm form, Runnable edit)
    {
        if (this.film == null)
        {
            BaseValue.edit(form.points, IValueListener.FLAG_UNMERGEABLE, (points) -> edit.run());
        }
        else
        {
            BaseValue.edit(this.film.replayEditor.getReplay().form, IValueListener.FLAG_UNMERGEABLE, (value) -> edit.run());
        }
    }

    /** The actor has a form of its own. It takes the handles without being made again, which would end a drag. */
    private void updateActor(PathForm form)
    {
        IEntity entity = this.film == null ? null : this.film.getController().getCurrentEntity();
        Form root = entity == null ? null : entity.getForm();
        Form actor = root == null || this.path.isEmpty() ? root : FormUtils.getForm(root, this.path);

        if (actor instanceof PathForm line)
        {
            for (ValuePathPoint value : form.points.getList())
            {
                ValuePathPoint point = line.points.getPoint(value.getId());

                if (point != null)
                {
                    point.copyHandles(value);
                }
            }
        }
    }

    /**
     * Puts a point in the middle of a Bezier curve, which stays as it is at the cursor and at the keyframes of the points next to it.
     *
     * @param index the point the piece starts at
     * @param x     where in the piece, from 0 to 1
     * @return its id, or null when there is no room for more
     */
    public String split(String shown, int index, float x)
    {
        PathForm form = this.getForm();

        if (form == null || form.points.getList().size() >= PathPoints.MAX)
        {
            return null;
        }

        List<PathPoint> added = new ArrayList<>();
        Runnable write = this.getKeys(form).prepare(this.getTick(), (points) -> added.add(PathHandles.split(points, index, x, form.closed.get())));

        return this.edit(shown, (points) ->
        {
            write.run();

            return points.insert(index + 1, added.get(0));
        });
    }

    /** Tells the timeline which handle of a point its keyframes move, or null for the point. */
    public void pickHandle(String point, PathHandles.Side side)
    {
        PathForm form = this.getForm();

        if (form != null)
        {
            form.editedHandle = side == null ? "" : PathPointTracks.getHandleBone(point, side);
        }
    }

    /**
     * Lists the track of a point that has no keyframes in a film.
     *
     * @return false when there is nothing to do: the point is not there, or its track is listed and hidden by the filter
     */
    public boolean list(String point)
    {
        PathForm form = this.getForm();

        if (this.film == null || form == null || !form.points.isPaged() || form.points.getPoint(point) == null || form.points.getListed().getId().equals(point))
        {
            return false;
        }

        form.points.setListed(point);
        this.film.replayEditor.updateChannelsList();

        return true;
    }

    /** Goes to the track of a point, as a click on it in the view does. */
    private void pick(String point)
    {
        PathForm form = this.getForm();

        if (form != null)
        {
            UIReplaysEditorUtils.pickForm(this.getEditor(), this.getCursor(), form, PathPointTracks.getBone(point));
        }
    }

    /** Puts a point after another one, and goes to it. */
    public void add(String after)
    {
        PathForm form = this.getForm();

        if (form != null)
        {
            int index = form.points.indexOf(after);
            boolean closed = form.closed.get();
            boolean middle = form.getCurveKind() == PathCurveKind.BEZIER && PathHandles.exists(form.points.getList().size(), index, closed, PathHandles.Side.AFTER);
            PathPoint point = this.getKeys(form).getPlaces(this.getTick()).createAfter(index, closed);
            String added = middle ? this.split(after, index, 0.5F) : this.edit(after, (points) -> points.insert(index + 1, point));

            if (added != null)
            {
                this.pick(added);
            }
        }
    }

    /** Joins the ends of the path of a film. */
    public void close()
    {
        PathForm form = this.getForm();

        if (form != null)
        {
            BaseValue.edit(this.film.replayEditor.getReplay().form, IValueListener.FLAG_UNMERGEABLE, (value) -> form.closed.set(true));
            this.film.getController().createEntities();
        }
    }

    public void remove(String point)
    {
        PathForm form = this.getForm();

        if (form == null)
        {
            return;
        }

        List<ValuePathPoint> list = form.points.getList();
        int index = form.points.indexOf(point);

        if (index >= 0 && list.size() > PathPoints.MIN)
        {
            this.edit(list.get(index == 0 ? 1 : index - 1).getId(), (points) ->
            {
                points.remove(point);

                return null;
            });
        }
    }

    public void reverse(String point)
    {
        this.edit(point, (points) ->
        {
            points.reverse();

            return null;
        });
    }

    /**
     * Changes the points of the form, in one undo step.
     *
     * @param shown the point whose keyframe is shown after it, if it has any
     * @return what the edit returns
     */
    public String edit(String shown, Function<ValuePathPoints, String> edit)
    {
        PathForm form = this.getForm();

        if (form == null)
        {
            return null;
        }

        String[] result = new String[1];

        this.editForm(form, () -> result[0] = edit.apply(form.points));

        if (this.film == null)
        {
            this.states.statesKeyframes.setState(this.states.statesKeyframes.getState());
        }
        else
        {
            this.film.replayEditor.updateChannelsList();
            this.film.getController().createEntities();
        }

        PathPointPicker.show(this.getEditor(), this.getCursor(), this.path, shown);

        return result[0];
    }
}
