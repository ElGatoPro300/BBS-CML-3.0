package mchorse.bbs_mod.ui.film.path;

import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.ValuePathPoint;
import mchorse.bbs_mod.forms.path.ValuePathPoints;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.utils.Axis;

import org.joml.Quaternionf;

import java.util.List;
import java.util.function.Function;

/** Edits the points of a path where its form has them, one at a time. The gizmo moves the transform that this one has. */
public class UIPathPoints extends UIElement implements UIPathPointBar.Host
{
    public final UIPropTransform transform;

    private final PathForm form;
    private final UITrackpad index;
    private String point = "";

    public UIPathPoints(PathForm form)
    {
        this.form = form;
        this.transform = new PointTransform();
        this.transform.callbacks(() -> this.getValue().point.preNotify(), () -> this.getValue().point.postNotify(), () -> this.getValue().point.preNotify(IValueListener.FLAG_UNMERGEABLE));
        UIPathPointFields.setup(this.transform);

        this.index = new UITrackpad((v) ->
        {
            List<ValuePathPoint> list = this.form.points.getList();

            this.pickPoint(list.get(Math.max(0, Math.min(list.size(), v.intValue()) - 1)).getId());
        });
        this.index.integer().tooltip(UIKeys.FORMS_PATH_POINT);

        UIPathPointBar bar = new UIPathPointBar(this);

        bar.prepend(this.index);

        this.column(5).vertical().stretch();
        this.add(bar, this.transform, new UIPathPointFields(this.transform));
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
        this.transform.setTransform(this.getValue().point.getOriginalValue());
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
        this.point = id;
        this.fill();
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

        this.edit((points) -> points.insert(index + 1, points.get().createAfter(index, this.form.closed.get())));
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
        /* An undo gives the point another transform, and the gizmo changes the one that is here */
        if (this.transform.getTransform() != this.getValue().point.getOriginalValue())
        {
            this.fill();
        }

        this.index.limit(1D, this.form.points.getList().size(), true);

        if (!this.index.isDragging() && !this.index.isFocused())
        {
            this.index.setValue(this.form.points.indexOf(this.getPoint()) + 1);
        }

        super.render(context);
    }

    private static class PointTransform extends UIPropTransform
    {
        @Override
        public void setR(Axis axis, double x, double y, double z)
        {
            super.setR(axis, 0D, 0D, z);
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
            if (this.getTransform() != null)
            {
                double size = UIPathPointFields.getEvenSize(this, x, y, z);

                super.setS(axis, size, size, size);
            }
        }
    }
}
