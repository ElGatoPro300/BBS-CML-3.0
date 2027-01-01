package mchorse.bbs_mod.ui.film.path;

import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.HandleKind;
import mchorse.bbs_mod.forms.path.PathCurveKind;
import mchorse.bbs_mod.forms.path.PathHandles;
import mchorse.bbs_mod.forms.path.ValuePathPoint;
import mchorse.bbs_mod.forms.path.ValuePathPoints;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.function.Function;

/**
 * Edits the points of a path where its form has them, one at a time, and the handles of the one that is picked. The gizmo moves the transform that this one
 * has, which is the one of the point or the place of a handle.
 */
public class UIPathPoints extends UIElement implements UIPathPointBar.Host
{
    /** How near two places of a handle are the same one. */
    private static final float SAME = 1.0e-4F;

    public final UIPropTransform transform;

    private final PathForm form;
    private final UITrackpad index;
    private final UICirculate handles;
    private final UICirculate part;
    private final UIElement bezier;
    private final UIPathPointFields fields;
    private String point = "";
    /** The handle that is moved in place of the point, or null. */
    private PathHandles.Side side;
    /** The place of that handle, for the controls that move a transform. */
    private final Transform handle = new Transform();

    public UIPathPoints(PathForm form)
    {
        this.form = form;
        this.transform = new PointTransform();
        this.transform.callbacks(() -> this.getEdited().preNotify(), () ->
        {
            if (this.getSide() != null)
            {
                this.moveHandle(this.getSide(), this.handle.translate);
            }

            this.getEdited().postNotify();
        }, () -> this.getEdited().preNotify(IValueListener.FLAG_UNMERGEABLE));
        UIPathPointFields.setup(this.transform);

        this.index = new UITrackpad((v) ->
        {
            List<ValuePathPoint> list = this.form.points.getList();

            this.pickPoint(list.get(Math.max(0, Math.min(list.size(), v.intValue()) - 1)).getId());
        });
        this.index.integer().tooltip(UIKeys.FORMS_PATH_POINT);

        UIPathPointBar bar = new UIPathPointBar(this);

        bar.prepend(this.index);

        this.handles = new UICirculate((b) -> this.setHandles(HandleKind.values()[b.getValue()]));
        /* In the order of HandleKind */
        this.handles.addLabel(UIKeys.FORMS_PATH_HANDLES_AUTOMATIC);
        this.handles.addLabel(UIKeys.FORMS_PATH_HANDLES_ALIGNED);
        this.handles.addLabel(UIKeys.FORMS_PATH_HANDLES_FREE);
        this.handles.addLabel(UIKeys.FORMS_PATH_HANDLES_VECTOR);
        this.handles.tooltip(UIKeys.FORMS_PATH_HANDLES_TOOLTIP);
        this.part = new UICirculate((b) -> this.pickHandle(this.getPoint(), b.getValue() == 0 ? null : PathHandles.Side.values()[b.getValue() - 1]));
        this.part.addLabel(UIKeys.FORMS_PATH_POINT);
        this.part.addLabel(UIKeys.FORMS_PATH_HANDLE_BEFORE);
        this.part.addLabel(UIKeys.FORMS_PATH_HANDLE_AFTER);
        this.part.tooltip(UIKeys.FORMS_PATH_HANDLE_TOOLTIP);
        this.bezier = UI.column(5, 0, UI.label(UIKeys.FORMS_PATH_HANDLES), this.handles, this.part);
        this.fields = new UIPathPointFields(this.transform);

        this.column(5).vertical().stretch();
        this.add(bar, this.bezier, this.transform, this.fields);
        this.fill();
    }

    private boolean isBezier()
    {
        return this.form.getCurveKind() == PathCurveKind.BEZIER;
    }

    /** What an edit of the gizmo changes: the transform of a point, or the point itself for its handles. */
    private BaseValue getEdited()
    {
        return this.getSide() == null ? this.getValue().point : this.getValue();
    }

    /** The handle that is edited, or null for the point. One that the path has not any more leaves its place to the point. */
    public PathHandles.Side getSide()
    {
        ValuePathPoint value = this.getValue();
        boolean there = this.side != null && this.isBezier()
            && PathHandles.exists(this.form.points.getList().size(), this.form.points.indexOf(value.getId()), this.form.closed.get(), this.side);

        return there ? this.side : null;
    }

    private Vector3f getHandle(PathHandles.Side side)
    {
        return PathHandles.get(this.form.points.getOriginal(), this.form.points.indexOf(this.getPoint()), this.form.closed.get(), side);
    }

    private void moveHandle(PathHandles.Side side, Vector3f place)
    {
        int index = this.form.points.indexOf(this.getPoint());

        this.form.points.editHandles((points) -> PathHandles.move(points, index, this.form.closed.get(), side, place));
    }

    public void setHandles(HandleKind kind)
    {
        int index = this.form.points.indexOf(this.getPoint());

        this.edit((points) ->
        {
            points.editHandles((list) -> PathHandles.change(list, index, this.form.closed.get(), kind));

            return null;
        });
    }

    public HandleKind getHandles()
    {
        return this.getValue().getHandles();
    }

    /** Pulls both handles out of the point that is edited, as a pen does. */
    public void pullHandles(PathHandles.Side side, Vector3f place)
    {
        int index = this.form.points.indexOf(this.getPoint());

        this.getValue().preNotify();
        this.form.points.editHandles((points) -> PathHandles.pull(points.get(index), side, place));
        this.getValue().postNotify();
    }

    /** @param side null for the point */
    public void pickHandle(String id, PathHandles.Side side)
    {
        this.point = id;
        this.side = side;
        this.fill();
    }

    /** The point that is edited. One that is not there any more leaves its place to the first one. */
    private ValuePathPoint getValue()
    {
        ValuePathPoint value = this.form.points.getPoint(this.point);

        if (value == null)
        {
            value = this.form.points.getList().get(0);
            this.point = value.getId();
        }

        return value;
    }

    private void fill()
    {
        PathHandles.Side side = this.getSide();

        if (side != null)
        {
            this.handle.translate.set(this.getHandle(side));
        }

        this.transform.setTransform(side == null ? this.getValue().point.getOriginalValue() : this.handle);
    }

    /** What belongs to a handle is not there for the other curves, and a handle has no turn nor size. */
    private void showParts()
    {
        boolean bezier = this.isBezier();
        boolean whole = this.getSide() == null;

        this.handles.setValue(this.getHandles().ordinal());
        this.part.setValue(whole ? 0 : this.getSide().ordinal() + 1);

        if (this.bezier.isVisible() != bezier || this.fields.isVisible() != whole)
        {
            this.bezier.setVisible(bezier);
            this.fields.setVisible(whole);

            if (this.hasParent())
            {
                this.getParentContainer().resize();
            }
        }
    }

    @Override
    public ValuePathPoints getPoints()
    {
        return this.form.points;
    }

    /** The id of the point that is edited. */
    public String getPoint()
    {
        return this.getValue().getId();
    }

    public void pickPoint(String id)
    {
        this.pickHandle(id, null);
    }

    /** Changes the points in one undo step, and picks the one with the id that the change gives, if it gives any. */
    public void edit(Function<ValuePathPoints, String> edit)
    {
        BaseValue.edit(this.form.points, IValueListener.FLAG_UNMERGEABLE, (points) ->
        {
            String picked = edit.apply(points);

            this.point = picked == null ? this.point : picked;
        });
        this.fill();
    }

    @Override
    public void addPoint()
    {
        int index = this.form.points.indexOf(this.getPoint());
        boolean closed = this.form.closed.get();
        boolean middle = this.isBezier() && PathHandles.exists(this.form.points.getList().size(), index, closed, PathHandles.Side.AFTER);

        this.edit((points) -> middle ? points.split(index, 0.5F, closed) : points.insert(index + 1, points.get().createAfter(index, closed)));
    }

    @Override
    public void removePoint()
    {
        List<ValuePathPoint> list = this.form.points.getList();
        String removed = this.getPoint();
        int index = this.form.points.indexOf(removed);

        this.edit((points) -> points.remove(removed) ? list.get(index == 0 ? 1 : index - 1).getId() : null);
    }

    @Override
    public void reversePoints()
    {
        BaseValue.edit(this.form.points, IValueListener.FLAG_UNMERGEABLE, ValuePathPoints::reverse);
    }

    @Override
    public void render(UIContext context)
    {
        PathHandles.Side side = this.getSide();

        /* An undo gives the point another transform, and the gizmo changes the one that is here. A handle can also move with the points next to it */
        if (side == null ? this.transform.getTransform() != this.getValue().point.getOriginalValue()
            : this.transform.getTransform() != this.handle || !this.handle.translate.equals(this.getHandle(side), SAME))
        {
            this.fill();
        }

        this.form.editedPoint = this.isBezier() ? this.getPoint() : "";
        this.showParts();

        this.index.limit(1D, this.form.points.getList().size(), true);

        if (!this.index.isDragging() && !this.index.isFocused())
        {
            this.index.setValue(this.form.points.indexOf(this.getPoint()) + 1);
        }

        super.render(context);
    }

    private class PointTransform extends UIPropTransform
    {
        @Override
        public void setR(Axis axis, double x, double y, double z)
        {
            if (UIPathPoints.this.getSide() == null)
            {
                super.setR(axis, 0D, 0D, z);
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
            if (this.getTransform() != null && UIPathPoints.this.getSide() == null)
            {
                double size = UIPathPointFields.getEvenSize(this, x, y, z);

                super.setS(axis, size, size, size);
            }
        }
    }
}
