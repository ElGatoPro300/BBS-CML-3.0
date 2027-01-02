package mchorse.bbs_mod.ui.film.path;

import mchorse.bbs_mod.forms.path.HandleKind;
import mchorse.bbs_mod.forms.path.PathHandles;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.utils.UI;

/** The handles of a point of a Bezier path: how they work, and which one the fields and the gizmo move in place of the point. */
public class UIPathHandles extends UIElement
{
    public interface Host
    {
        /** Whether the path has handles: the other curves have none. */
        boolean isBezier();

        HandleKind getHandles();

        void setHandles(HandleKind kind);

        /** The handle that is moved, or null for the point. */
        PathHandles.Side getSide();

        void pickHandle(PathHandles.Side side);
    }

    private final Host host;
    private final UICirculate kind;
    private final UICirculate part;
    /** What only a point has, and not a handle. */
    private final UIElement whole;

    public UIPathHandles(Host host, UIElement whole)
    {
        this.host = host;
        this.whole = whole;
        this.kind = new UICirculate((b) -> this.host.setHandles(HandleKind.values()[b.getValue()]));
        /* In the order of HandleKind */
        this.kind.addLabel(UIKeys.FORMS_PATH_HANDLES_AUTOMATIC);
        this.kind.addLabel(UIKeys.FORMS_PATH_HANDLES_ALIGNED);
        this.kind.addLabel(UIKeys.FORMS_PATH_HANDLES_FREE);
        this.kind.addLabel(UIKeys.FORMS_PATH_HANDLES_VECTOR);
        this.kind.tooltip(UIKeys.FORMS_PATH_HANDLES_TOOLTIP);
        this.part = new UICirculate((b) -> this.host.pickHandle(b.getValue() == 0 ? null : PathHandles.Side.values()[b.getValue() - 1]));
        this.part.addLabel(UIKeys.FORMS_PATH_POINT);
        this.part.addLabel(UIKeys.FORMS_PATH_HANDLE_BEFORE);
        this.part.addLabel(UIKeys.FORMS_PATH_HANDLE_AFTER);
        this.part.tooltip(UIKeys.FORMS_PATH_HANDLE_TOOLTIP);

        this.column(5).vertical().stretch();
        this.add(UI.label(UIKeys.FORMS_PATH_HANDLES), this.kind, this.part);
    }

    /** Shows what there is now. The panel calls it before it is drawn, as a hidden element does nothing by itself. */
    public void update()
    {
        PathHandles.Side side = this.host.getSide();
        boolean bezier = this.host.isBezier();

        this.kind.setValue(this.host.getHandles().ordinal());
        this.part.setValue(side == null ? 0 : side.ordinal() + 1);

        if (this.isVisible() != bezier || this.whole.isVisible() != (side == null))
        {
            this.setVisible(bezier);
            this.whole.setVisible(side == null);

            if (this.hasParent())
            {
                this.getParentContainer().resize();
            }
        }
    }
}
