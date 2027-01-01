package mchorse.bbs_mod.ui.film.path;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.GroupApplication;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.PathHandles;
import mchorse.bbs_mod.forms.path.PathPointTracks;
import mchorse.bbs_mod.forms.path.PathPoints;
import mchorse.bbs_mod.forms.path.PathView;
import mchorse.bbs_mod.forms.path.ValuePathPoint;
import mchorse.bbs_mod.forms.path.ValuePathPoints;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.film.replays.PathPointPicker;
import mchorse.bbs_mod.ui.film.replays.ReplayViewportInput;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditorUtils;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPathPointKeyframeFactory;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.keyframes.curves.TransformKeys;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.List;
import java.util.function.Function;
import java.util.function.ObjIntConsumer;

/**
 * The main view of a film for drawing a path of the replay that is edited. What is seen is the form of the actor, which has what the tracks
 * say; what is changed is the one of the replay, or the track of a point that has keyframes.
 */
public class FilmPathDrawHost implements PathDrawTool.Host
{
    private final UIFilmPanel panel;

    /** What is being drawn, or null: the replay, where the path is in its form and the point that is picked. */
    private Replay replay;
    private String path;
    private String point;

    /** The keyframe that a drag moves, or null when it moves the point of the form. */
    private Keyframe<Transform> keyframe;
    /** The handle that a drag moves, or null when it moves the point. */
    private PathHandles.Side side;
    private boolean moved;

    public FilmPathDrawHost(UIFilmPanel panel)
    {
        this.panel = panel;
    }

    /** Whether the view is for editing now, and not for playing an actor or for the hands. */
    private boolean canDraw()
    {
        UIFilmController controller = this.panel.getController();

        /* The bar of the view asks before the panel is whole */
        return controller != null && this.panel.replayEditor != null && this.panel.recorder != null && !controller.isControlling() && !controller.isRecording() && !this.panel.recorder.isRecording()
            && !controller.handEditor.active() && !this.panel.replayEditor.getCategory().isPov()
            && controller.getPovMode() != UIFilmController.CAMERA_MODE_FIRST_PERSON;
    }

    /** The form of the actor. */
    private Form getRoot()
    {
        IEntity entity = this.canDraw() ? this.panel.getController().getCurrentEntity() : null;

        return entity == null ? null : entity.getForm();
    }

    /** The point whose keyframe is open in the timeline, or null. */
    private ValuePathPoint getOpenPoint()
    {
        UIKeyframeEditor editor = this.panel.replayEditor.keyframeEditor;

        return editor != null && editor.editor instanceof UIPathPointKeyframeFactory factory ? factory.getPoint() : null;
    }

    /** The path to draw: the one of the keyframe that is open, or else the first one there is in the form. */
    private PathForm findForm(Form root)
    {
        /* Without an actor the panel can be one that is still being made, which has no timeline */
        if (root == null)
        {
            return null;
        }

        ValuePathPoint open = this.getOpenPoint();
        Form form = open == null ? null : FormUtils.getForm(root, FormUtils.getPath(FormUtils.getForm(open)));

        return form instanceof PathForm pathForm ? pathForm : findPath(root);
    }

    private static PathForm findPath(Form form)
    {
        if (form == null || form instanceof PathForm)
        {
            return (PathForm) form;
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            PathForm found = findPath(part.getForm());

            if (found != null)
            {
                return found;
            }
        }

        return null;
    }

    private PathTimeline getTimeline()
    {
        return PathTimeline.of(this.panel, this.path);
    }

    @Override
    public void start()
    {
        PathForm form = this.findForm(this.getRoot());
        ValuePathPoint open = this.getOpenPoint();

        this.replay = form == null ? null : this.panel.replayEditor.getReplay();
        this.path = form == null ? null : FormUtils.getPath(form);
        this.point = open == null ? null : open.getId();
    }

    @Override
    public void stop()
    {
        this.replay = null;
        this.path = null;
        this.point = null;
        this.keyframe = null;
        this.side = null;
        this.moved = false;
    }

    @Override
    public PathForm getForm()
    {
        Form root = this.getRoot();

        if (root == null || this.path == null)
        {
            return this.findForm(root);
        }

        Form form = this.replay != this.panel.replayEditor.getReplay() ? null : this.path.isEmpty() ? root : FormUtils.getForm(root, this.path);

        return form instanceof PathForm pathForm && FormUtils.getPath(form).equals(this.path) ? pathForm : null;
    }

    /** From the path to the world, measured from the camera, or null when the path is not in the scene. */
    private Matrix4f getMatrix()
    {
        PathForm form = this.getForm();

        if (form == null)
        {
            return null;
        }

        Vector3d camera = this.panel.getCamera().position;
        IEntity entity = this.panel.getController().getCurrentEntity();
        Form root = entity.getForm();
        Matrix4f path = FormUtilsClient.collectMatrices(root, entity, 0F).get(FormUtils.getPath(form)).matrix();

        if (path == null)
        {
            return null;
        }

        Replay replay = this.panel.replayEditor.getReplay();
        Matrix4f still = BaseFilmController.getMatrixForRenderWithRotation(entity, camera.x, camera.y, camera.z, 0F);
        Matrix4f held = BaseFilmController.getTotalMatrix(this.panel.getController().getEntities(), root.getHold(), still, camera.x, camera.y, camera.z, 0F, 0).a;
        Matrix4f place = new Matrix4f(held == null ? still : held);
        Matrix4f group = GroupApplication.transform(replay, replay.getTick(this.panel.getCursor()));

        if (group != null)
        {
            place.mul(group);
        }

        return place.mul(path);
    }

    @Override
    public PathView getView(UIContext context)
    {
        Matrix4f matrix = this.getMatrix();

        if (matrix == null)
        {
            return null;
        }

        Camera camera = this.panel.getCamera();
        Area area = this.panel.preview.getViewport();

        return new PathView(new Matrix4f(camera.projection).mul(camera.view).mul(matrix), area.x, area.y, area.w, area.h);
    }

    /** On the block under the pointer, unless points are put in the air. */
    @Override
    public Vector3f getSurface(UIContext context)
    {
        Vector3d hit = BBSSettings.editorPathSurfaces.get() ? ReplayViewportInput.traceBlock(this.panel, context, this.panel.preview.getViewport()) : null;
        Matrix4f matrix = hit == null ? null : this.getMatrix();

        return matrix == null ? null : matrix.invert().transformPosition(hit.sub(this.panel.getCamera().position).get(new Vector3f()));
    }

    /** By the blocks of the world, wherever the path is. */
    @Override
    public Vector3f snap(Vector3f place)
    {
        Matrix4f matrix = this.getMatrix();

        if (matrix == null)
        {
            return place;
        }

        Vector3d camera = this.panel.getCamera().position;
        Vector3d world = new Vector3d(matrix.transformPosition(new Vector3f(place))).add(camera).mul(PathDrawTool.SNAP).round().div(PathDrawTool.SNAP);

        return matrix.invert().transformPosition(world.sub(camera).get(new Vector3f()));
    }

    /** A path whose points have keyframes is not one that nobody touched. */
    @Override
    public boolean isFresh(PathForm form)
    {
        if (!form.points.isDefault())
        {
            return false;
        }

        for (ValuePathPoint point : form.points.getList())
        {
            if (this.getChannel(point.getId()) != null)
            {
                return false;
            }
        }

        return true;
    }

    /** The track of a point, or null when it has no keyframes. */
    @SuppressWarnings("unchecked")
    private KeyframeChannel<Transform> getChannel(String point)
    {
        KeyframeChannel<?> channel = this.panel.replayEditor.getReplay().properties.properties.get(PathPointTracks.getTrack(this.path, point));

        return channel == null || channel.isEmpty() || !(channel.get(0).getValue() instanceof Transform) ? null : (KeyframeChannel<Transform>) channel;
    }

    @Override
    public String getPoint()
    {
        ValuePathPoints points = this.getForm().points;

        return this.point != null && points.getPoint(this.point) != null ? this.point : points.getList().get(0).getId();
    }

    /** Shows its keyframe in the timeline, if it has any. The cursor stays, and a point without keyframes gets none. */
    @Override
    public void pickPoint(String id)
    {
        this.point = id;
        this.getTimeline().pickHandle(id, null);
        PathPointPicker.show(this.panel.replayEditor.keyframeEditor, this.panel, this.path, id);
    }

    @Override
    public void edit(Function<ValuePathPoints, String> edit)
    {
        String picked = this.getTimeline().edit(this.getPoint(), edit);

        this.point = picked == null ? this.point : picked;
    }

    @Override
    public void split(int index, float x)
    {
        String picked = this.getTimeline().split(this.getPoint(), index, x);

        this.point = picked == null ? this.point : picked;
    }

    @Override
    public void close()
    {
        this.getTimeline().close();
    }

    /** A point with keyframes is moved in the one that is closest to the cursor, which goes there, as the gizmo does. */
    @Override
    public void startMove(String id)
    {
        KeyframeChannel<Transform> channel = this.getChannel(id);

        this.moved = false;
        this.keyframe = null;
        this.side = null;

        if (this.panel.isRunning())
        {
            this.panel.togglePlayback();
        }

        if (channel != null)
        {
            int tick = this.panel.replayEditor.getReplay().getTick(this.panel.getCursor());
            KeyframeSegment<Transform> segment = channel.find(tick);

            this.keyframe = segment == null ? channel.get(0) : segment.getClosest();
            this.keyframe.preNotify(IValueListener.FLAG_UNMERGEABLE);

            if ((int) this.keyframe.getTick() != tick)
            {
                this.panel.setCursor((int) this.keyframe.getTick());
            }
        }

        this.pickPoint(id);
    }

    /** As the point, in its keyframe or in the form. The timeline shows the handle while it is moved. */
    @Override
    public void startHandle(String id, PathHandles.Side side)
    {
        this.startMove(id);
        this.side = side;
        this.getTimeline().pickHandle(id, side);

        if (this.keyframe != null)
        {
            this.getTimeline().giveHandles(id);
        }
    }

    /** The point that was just put has no keyframes. */
    @Override
    public void pullHandles(PathHandles.Side side, Vector3f place)
    {
        this.side = side;
        this.editHandles((points, index) -> PathHandles.pull(points.get(index), side, place));
    }

    @Override
    public void changeHandles()
    {
        ValuePathPoint point = this.getForm().points.getPoint(this.getPoint());

        this.getTimeline().setHandles(point.getId(), point.getHandles().next());
    }

    /** Changes the handles of the picked point, only in the path that is seen: the one of the replay changes once, when the button is released. */
    private void editHandles(ObjIntConsumer<PathPoints> edit)
    {
        ValuePathPoints values = this.getForm().points;
        PathPoints points = values.get();
        int index = values.indexOf(this.getPoint());

        this.moved = true;
        edit.accept(points, index);
        values.getList().get(index).setHandles(points.get(index));
    }

    @Override
    public void move(Vector3f place)
    {
        this.moved = true;

        if (this.side != null)
        {
            if (this.keyframe != null)
            {
                this.getTimeline().moveHandle(this.getPoint(), this.side, this.keyframe, List.of(), place);
            }
            else
            {
                this.editHandles((points, index) -> PathHandles.move(points, index, this.getForm().closed.get(), this.side, place));
            }
        }
        else if (this.keyframe != null)
        {
            this.keyframe.preNotify();
            TransformKeys.edit(this.keyframe, (transform) -> transform.translate.set(place));
            this.keyframe.postNotify();

            UIPropTransform fields = UIReplaysEditorUtils.getEditableTransform(this.panel.replayEditor.keyframeEditor);

            if (fields != null)
            {
                fields.refillTransform();
            }
        }
        else
        {
            /* Only the one that is seen: the one of the replay changes once, when the button is released */
            ValuePathPoint value = this.getForm().points.getPoint(this.getPoint());
            Transform transform = value.point.getOriginalValue().copy();

            transform.translate.set(place);
            value.point.setDirect(transform);
        }
    }

    @Override
    public void endMove()
    {
        if (this.keyframe != null)
        {
            this.keyframe.preNotify(IValueListener.FLAG_UNMERGEABLE);
        }
        else if (this.moved)
        {
            String id = this.getPoint();
            ValuePathPoint seen = this.getForm().points.getPoint(id);
            Transform transform = seen.point.getOriginalValue().copy();

            this.getTimeline().edit(id, (points) ->
            {
                points.getPoint(id).point.setDirect(transform);
                points.getPoint(id).copyHandles(seen);

                return id;
            });
        }

        this.keyframe = null;
        this.side = null;
        this.moved = false;
    }
}
