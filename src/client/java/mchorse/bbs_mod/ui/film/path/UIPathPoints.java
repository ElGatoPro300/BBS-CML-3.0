package mchorse.bbs_mod.ui.film.path;

import mchorse.bbs_mod.forms.path.PathPoint;
import mchorse.bbs_mod.forms.path.PathPoints;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.function.Consumer;

/** Edits one point of a path at a time, and which points there are. The gizmo moves the transform that this one has. */
public class UIPathPoints extends UIElement
{
    /** Which point is edited; it stays when the editor is made again for another keyframe. */
    private static int selected;

    public final UIPropTransform transform;

    private final Host host;
    private final UITrackpad index;
    private final UITrackpad turn;
    private final UITrackpad size;
    private final UIIcon remove;

    public interface Host
    {
        /** The points that are shown and edited. */
        PathPoints getPoints();

        boolean isClosed();

        void preNotify(int flag);

        void postNotify();

        /** Changes which points there are, everywhere they are, in one undo step. */
        void editList(Consumer<PathPoints> edit);
    }

    public static void select(int index)
    {
        selected = Math.max(0, index);
    }

    public UIPathPoints(Host host)
    {
        this.host = host;
        this.transform = new PointTransform();
        this.transform.callbacks(() -> host.preNotify(0), host::postNotify, () -> host.preNotify(IValueListener.FLAG_UNMERGEABLE)).noScale().noPivot().setRotationVisible(false);

        this.index = new UITrackpad((v) -> this.pick(v.intValue() - 1));
        this.index.integer().tooltip(UIKeys.FORMS_PATH_POINT);

        this.turn = new UITrackpad((v) -> this.editPoint((point) -> point.setTurn(v.floatValue())));
        this.turn.degrees().tooltip(UIKeys.FORMS_PATH_TURN);

        this.size = new UITrackpad((v) -> this.editPoint((point) -> point.setSize(v.floatValue())));
        this.size.limit(0D).tooltip(UIKeys.FORMS_PATH_SIZE);

        UIIcon add = new UIIcon(Icons.ADD, (b) -> this.addPoint());
        UIIcon reverse = new UIIcon(Icons.REVERSE, (b) -> this.host.editList(PathPoints::reverse));

        this.remove = new UIIcon(Icons.REMOVE, (b) -> this.removePoint());
        add.tooltip(UIKeys.FORMS_PATH_ADD);
        this.remove.tooltip(UIKeys.FORMS_PATH_REMOVE);
        reverse.tooltip(UIKeys.FORMS_PATH_REVERSE);

        this.column(5).vertical().stretch();
        this.add(UI.row(5, 0, 20, this.index, add, this.remove, reverse), this.transform);
        this.add(UI.label(UIKeys.FORMS_PATH_TURN).marginTop(6), this.turn, UI.label(UIKeys.FORMS_PATH_SIZE).marginTop(6), this.size);
        this.fill();
    }

    public int getIndex()
    {
        return Math.max(0, Math.min(selected, this.host.getPoints().size() - 1));
    }

    public void pick(int index)
    {
        select(Math.min(index, this.host.getPoints().size() - 1));
        this.fill();
    }

    private void addPoint()
    {
        int index = this.getIndex();
        boolean closed = this.host.isClosed();

        this.host.editList((points) -> points.insertAfter(index, closed));
        this.pick(index + 1);
    }

    /** Puts a point at a place after the one that is edited, or before the first one when that end is closer. */
    public void addPoint(Vector3f place)
    {
        int index = this.getIndex();
        boolean before = index == 0 && this.host.getPoints().size() > 1;

        this.host.editList((points) ->
        {
            PathPoint point = points.get(Math.min(index, points.size() - 1)).copy();

            point.getPlace().set(place);
            points.insert(before ? 0 : index + 1, point);
        });
        this.pick(before ? 0 : index + 1);
    }

    private void removePoint()
    {
        int index = this.getIndex();

        this.host.editList((points) -> points.remove(index));
        this.pick(Math.max(0, index - 1));
    }

    private void editPoint(Consumer<PathPoint> edit)
    {
        this.host.preNotify(0);
        edit.accept(this.host.getPoints().get(this.getIndex()));
        this.host.postNotify();
    }

    private void fill()
    {
        PathPoints points = this.host.getPoints();
        PathPoint point = points.get(this.getIndex());

        this.index.limit(1D, points.size(), true);
        this.index.setValue(this.getIndex() + 1);
        this.remove.setEnabled(points.size() > PathPoints.MIN);
        this.transform.setTransform(point.transform);
        this.fillPoint(point);
    }

    private void fillPoint(PathPoint point)
    {
        if (!this.turn.isDragging() && !this.turn.isFocused())
        {
            this.turn.setValue(point.getTurn());
        }

        if (!this.size.isDragging() && !this.size.isFocused())
        {
            this.size.setValue(point.getSize());
        }
    }

    @Override
    public void render(UIContext context)
    {
        PathPoint point = this.host.getPoints().get(this.getIndex());

        /* An undo makes the points again, and the gizmo changes the ones that are here */
        if (this.transform.getTransform() != point.transform || this.index.getValue() != this.getIndex() + 1)
        {
            this.fill();
        }

        this.fillPoint(point);

        super.render(context);
    }

    /** Only the turn around the curve and an even size mean something for a point. */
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
            Transform point = this.getTransform();

            if (point == null)
            {
                return;
            }

            float size = point.scale.x;
            double value = Math.abs(x - size) >= Math.abs(y - size) ? x : y;

            value = Math.max(0D, Math.abs(value - size) >= Math.abs(z - size) ? value : z);
            super.setS(axis, value, value, value);
        }
    }
}
