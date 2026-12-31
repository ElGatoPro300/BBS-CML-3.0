package mchorse.bbs_mod.ui.film.path;

import mchorse.bbs_mod.forms.path.PathPoint;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.pose.Transform;

/** The turn and the size of a point of a path: of its transform, only the turn around the curve and an even size mean something. */
public class UIPathPointFields extends UIElement
{
    private final UIPropTransform transform;
    private final UITrackpad turn;
    private final UITrackpad size;

    /** The size to give to the three axes when one of them, or all, are changed. */
    public static double getEvenSize(Transform point, double x, double y, double z)
    {
        float size = point.scale.x;
        double value = Math.abs(x - size) >= Math.abs(y - size) ? x : y;

        return Math.max(0D, Math.abs(value - size) >= Math.abs(z - size) ? value : z);
    }

    /** Leaves in the controls of a transform what a point has, which is its place. */
    public static void setup(UIPropTransform transform)
    {
        transform.noScale().noPivot().setRotationVisible(false);
    }

    public UIPathPointFields(UIPropTransform transform)
    {
        this.transform = transform;

        this.turn = new UITrackpad((v) -> this.transform.setR(null, 0D, 0D, v));
        this.turn.degrees().tooltip(UIKeys.FORMS_PATH_TURN);
        this.size = new UITrackpad((v) -> this.transform.setS(null, v, v, v));
        this.size.limit(0D).tooltip(UIKeys.FORMS_PATH_SIZE);

        this.column(5).vertical().stretch();
        this.add(UI.label(UIKeys.FORMS_PATH_TURN).marginTop(6), this.turn, UI.label(UIKeys.FORMS_PATH_SIZE).marginTop(6), this.size);
    }

    @Override
    public void render(UIContext context)
    {
        if (this.transform.getTransform() != null)
        {
            PathPoint point = new PathPoint(this.transform.getTransform());

            fill(this.turn, point.getTurn());
            fill(this.size, point.getSize());
        }

        super.render(context);
    }

    private static void fill(UITrackpad trackpad, float value)
    {
        if (!trackpad.isDragging() && !trackpad.isFocused())
        {
            trackpad.setValue(value);
        }
    }
}
