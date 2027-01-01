package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.HandleKind;
import mchorse.bbs_mod.forms.path.PathCurveKind;
import mchorse.bbs_mod.forms.path.PathHandles;
import mchorse.bbs_mod.forms.path.PathPointTracks;
import mchorse.bbs_mod.forms.path.ValuePathPoint;
import mchorse.bbs_mod.forms.path.ValuePathPoints;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.path.PathDrawTool;
import mchorse.bbs_mod.ui.film.path.PathTimeline;
import mchorse.bbs_mod.ui.film.path.UIPathHandles;
import mchorse.bbs_mod.ui.film.path.UIPathPointBar;
import mchorse.bbs_mod.ui.film.path.UIPathPointFields;
import mchorse.bbs_mod.ui.film.path.UIPathPoints;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.List;
import java.util.function.Consumer;

/** A point of a path at a keyframe of its track. */
public class UIPathPointKeyframeFactory extends UITransformKeyframeFactory implements UIPathPointBar.Host, UIPathHandles.Host
{
    private final ValuePathPoint point;
    private final UIPathHandles handles;
    /** The place of the handle that is moved, for the controls that move a transform. */
    private final Transform handle = new Transform();
    /** Draws the path in the view of the film. */
    private final UIToggle draw = new UIToggle(UIKeys.FORMS_PATH_DRAW, (b) -> this.toggleDrawing());

    /** @return null when the keyframe is not of the track of a point */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static UIKeyframeFactory create(Keyframe keyframe, UIKeyframes editor)
    {
        UIKeyframeSheet sheet = editor.getGraph().getSheet(keyframe);

        return sheet != null && sheet.property != null && sheet.property.getParent() instanceof ValuePathPoint point ? new UIPathPointKeyframeFactory(keyframe, editor, point) : null;
    }

    private UIPathPointKeyframeFactory(Keyframe<Transform> keyframe, UIKeyframes editor, ValuePathPoint point)
    {
        super(keyframe, editor);

        this.point = point;
        this.draw.tooltip(UIKeys.FORMS_PATH_DRAW_TOOLTIP);

        UIPathPointFields.setup(this.transform);

        UIPathPointFields fields = new UIPathPointFields(this.transform);

        this.handles = new UIPathHandles(this, fields);
        this.scroll.prepend(this.handles);
        this.scroll.prepend(new UIPathPointBar(this));
        this.scroll.add(fields);

        if (editor instanceof UIFilmKeyframes)
        {
            this.scroll.add(this.draw);
        }
    }

    @Override
    protected UIPoseTransforms createTransform()
    {
        return new PointTransforms(this);
    }

    private PathDrawTool getDrawTool()
    {
        UIFilmPanel panel = this.getParent(UIFilmPanel.class);

        return panel == null ? null : panel.preview.getPathTool();
    }

    private void toggleDrawing()
    {
        PathDrawTool tool = this.getDrawTool();

        if (tool != null)
        {
            tool.toggle();
        }
    }

    public ValuePathPoint getPoint()
    {
        return this.point;
    }

    /** The bone that the gizmo is on, given the one of the point: the handle that is moved has its own. */
    public String getBone(String point)
    {
        PathHandles.Side side = this.getSide();

        return side == null ? point : point.substring(0, point.length() - StringUtils.fileName(point).length()) + PathPointTracks.getHandleBone(this.point.getId(), side);
    }

    @Override
    public boolean isBezier()
    {
        PathForm form = this.getForm();

        return form != null && form.getCurveKind() == PathCurveKind.BEZIER;
    }

    @Override
    public HandleKind getHandles()
    {
        return this.point.getHandles();
    }

    @Override
    public void setHandles(HandleKind kind)
    {
        this.edit((timeline) -> timeline.setHandles(this.point.getId(), kind));
        this.fill();
    }

    /** It is kept in the form, as each keyframe has an editor of its own, and it is of one point only. */
    @Override
    public PathHandles.Side getSide()
    {
        PathForm form = this.getForm();
        PathHandles.Side side = this.isBezier() && this.point.getId().equals(PathPointTracks.getHandlePoint(form.editedHandle)) ? PathPointTracks.getHandleSide(form.editedHandle) : null;

        return side != null && PathHandles.exists(form.points.getList().size(), form.points.indexOf(this.point.getId()), form.closed.get(), side) ? side : null;
    }

    @Override
    public void pickHandle(PathHandles.Side side)
    {
        this.edit((timeline) -> timeline.pickHandle(this.point.getId(), side));
        this.fill();
    }

    private Vector3f getHandle(PathHandles.Side side)
    {
        Vector3f[] place = {new Vector3f()};

        this.edit((timeline) -> place[0] = timeline.getHandle(this.point.getId(), this.keyframe, side));

        return place[0];
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void moveHandle(PathHandles.Side side, Vector3f place)
    {
        if (this.transform.isEditing() && this.point.getHandles().isDerived())
        {
            /* A drag goes on in the next frame: another kind of handles is then a step of undo of its own, and undoing the drag puts it back where it was */
            this.edit((timeline) -> timeline.giveHandles(this.point.getId()));

            return;
        }

        UIKeyframeSheet sheet = this.editor.getGraph().getSheet(this.keyframe);
        List<Keyframe<Transform>> selected = sheet == null ? List.of() : (List) sheet.selection.getSelected();

        this.edit((timeline) -> timeline.moveHandle(this.point.getId(), side, this.keyframe, selected, place));
        this.handle.translate.set(this.getHandle(side));
    }

    private void fill()
    {
        PathHandles.Side side = this.getSide();

        if (side != null)
        {
            this.handle.translate.set(this.getHandle(side));
        }

        this.transform.setTransform(side == null ? this.keyframe.getValue() : this.handle);
    }

    /** A handle can also move with the points next to it, with an undo and while it is drawn in the view. */
    private void updateHandle()
    {
        PathForm form = this.getForm();

        /* An animation state plays in the same form that it is edited in, which draws the handles of this point */
        if (form != null)
        {
            form.editedPoint = this.point.getId();
        }

        PathHandles.Side side = this.getSide();

        if (side == null ? this.transform.getTransform() == this.handle : this.transform.getTransform() != this.handle || !this.handle.translate.equals(this.getHandle(side), UIPathPoints.SAME))
        {
            this.fill();
        }

        this.handles.update();
    }

    @Override
    protected void onRemove(UIElement parent)
    {
        super.onRemove(parent);

        PathForm form = this.getForm();

        if (form != null)
        {
            form.editedPoint = "";
        }
    }

    @Override
    public void render(UIContext context)
    {
        this.updateHandle();

        PathDrawTool tool = this.draw.hasParent() ? this.getDrawTool() : null;

        if (tool != null)
        {
            this.draw.setEnabled(tool.isAvailable());
            this.draw.setValue(tool.isActive());
        }

        super.render(context);
    }

    private void edit(Consumer<PathTimeline> edit)
    {
        PathTimeline timeline = PathTimeline.of(this.editor, this.getForm());

        if (timeline != null)
        {
            edit.accept(timeline);
        }
    }

    private PathForm getForm()
    {
        return FormUtils.getForm(this.point) instanceof PathForm form ? form : null;
    }

    @Override
    public ValuePathPoints getPoints()
    {
        return this.point.getParent() instanceof ValuePathPoints points ? points : null;
    }

    @Override
    public void addPoint()
    {
        this.edit((timeline) -> timeline.add(this.point.getId()));
    }

    @Override
    public void removePoint()
    {
        this.edit((timeline) -> timeline.remove(this.point.getId()));
    }

    @Override
    public void reversePoints()
    {
        this.edit((timeline) -> timeline.reverse(this.point.getId()));
    }

    private static class PointTransforms extends UIPoseTransforms
    {
        private final UIPathPointKeyframeFactory path;

        private PointTransforms(UIPathPointKeyframeFactory editor)
        {
            super(editor);

            this.path = editor;
        }

        private boolean isHandle()
        {
            return this.getTransform() == this.path.handle;
        }

        @Override
        public void setT(Axis axis, double x, double y, double z)
        {
            if (this.isHandle())
            {
                PathHandles.Side side = this.path.getSide();

                /* The path can stop having it while it is dragged */
                if (side != null)
                {
                    this.path.moveHandle(side, new Vector3f((float) x, (float) y, (float) z));
                }
            }
            else
            {
                super.setT(axis, x, y, z);
            }
        }

        @Override
        public void pasteTranslation(Vector3d translation)
        {
            if (this.isHandle())
            {
                this.setT(null, translation.x, translation.y, translation.z);
                this.refillTransform();
            }
            else
            {
                super.pasteTranslation(translation);
            }
        }

        @Override
        public void setR(Axis axis, double x, double y, double z)
        {
            if (!this.isHandle())
            {
                super.setR(axis, 0D, 0D, z);
            }
        }

        @Override
        public void pasteRotation(Vector3d rotation)
        {
            if (!this.isHandle())
            {
                super.pasteRotation(rotation);
            }
        }

        @Override
        public void pasteScale(Vector3d scale)
        {
            if (!this.isHandle())
            {
                super.pasteScale(scale);
            }
        }

        @Override
        public void setRQuat(Quaternionf quat)
        {}

        @Override
        protected void applyRotationMode(boolean quaternion)
        {}

        @Override
        public void setS(Axis axis, double x, double y, double z)
        {
            if (this.getTransform() != null && !this.isHandle())
            {
                double size = UIPathPointFields.getEvenSize(this, x, y, z);

                super.setS(axis, size, size, size);
            }
        }
    }
}
