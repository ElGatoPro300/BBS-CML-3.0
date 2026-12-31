package mchorse.bbs_mod.ui.film.path;

import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.PathPoint;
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
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3f;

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

    /** Where the points are at the cursor. The form of a replay has none of what its tracks say. */
    private PathPoints getPlaces(PathForm form)
    {
        FormProperties properties = this.film == null ? this.states.statesKeyframes.getState().properties : this.film.replayEditor.getReplay().properties;
        PathPoints points = new PathPoints();
        int cursor = this.getCursor().getCursor();
        int tick = this.film == null ? cursor : this.film.replayEditor.getReplay().getTick(cursor);

        for (ValuePathPoint value : form.points.getList())
        {
            KeyframeChannel<?> channel = properties.properties.get(PathPointTracks.getTrack(this.path, value.getId()));
            Object place = channel == null || channel.isEmpty() ? null : channel.interpolate(tick);

            points.add(new PathPoint(place instanceof Transform transform ? transform : value.point.getOriginalValue()));
        }

        return points;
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
            PathPoint point = this.getPlaces(form).createAfter(index, form.closed.get());
            String added = this.edit(after, (points) -> points.insert(index + 1, point));

            if (added != null)
            {
                this.pick(added);
            }
        }
    }

    /**
     * Puts a point at a place after another one, or before the first one of the path when that is the other one.
     *
     * @return the point that the next one goes after
     */
    public String addAt(String after, Vector3f place)
    {
        PathForm form = this.getForm();

        if (form == null)
        {
            return after;
        }

        int index = Math.max(0, form.points.indexOf(after));
        PathPoint point = this.getPlaces(form).get(index).copy();

        point.getPlace().set(place);

        String added = this.edit(after, (points) -> points.insert(index == 0 ? 0 : index + 1, point));

        return added == null ? after : added;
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
     * Changes which points there are, in one undo step.
     *
     * @param shown the point whose keyframe is shown after it, if it has any
     * @return what the edit returns
     */
    private String edit(String shown, Function<ValuePathPoints, String> edit)
    {
        PathForm form = this.getForm();

        if (form == null)
        {
            return null;
        }

        String[] result = new String[1];

        if (this.film == null)
        {
            BaseValue.edit(form.points, IValueListener.FLAG_UNMERGEABLE, (points) -> result[0] = edit.apply(points));
            this.states.statesKeyframes.setState(this.states.statesKeyframes.getState());
        }
        else
        {
            /* The values inside of the form of a replay tell nobody: the one that has the form does */
            BaseValue.edit(this.film.replayEditor.getReplay().form, IValueListener.FLAG_UNMERGEABLE, (value) -> result[0] = edit.apply(form.points));
            this.film.replayEditor.updateChannelsList();
            this.film.getController().createEntities();
        }

        PathPointPicker.show(this.getEditor(), this.getCursor(), this.path, shown);

        return result[0];
    }
}
