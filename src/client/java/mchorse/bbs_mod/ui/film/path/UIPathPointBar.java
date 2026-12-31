package mchorse.bbs_mod.ui.film.path;

import mchorse.bbs_mod.forms.path.PathPoints;
import mchorse.bbs_mod.forms.path.ValuePathPoints;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** Says which point of a path is edited, and which points there are. */
public class UIPathPointBar extends UIElement
{
    private final Host host;
    private final UITrackpad index;
    private final UIIcon add;
    private final UIIcon remove;

    public interface Host
    {
        ValuePathPoints getPoints();

        /** The id of the point that is edited. */
        String getPoint();

        void pickPoint(String id);

        /** Puts a point after the one that is edited. */
        void addPoint();

        void removePoint();

        void reversePoints();
    }

    public UIPathPointBar(Host host)
    {
        this.host = host;

        this.index = new UITrackpad((v) ->
        {
            ValuePathPoints points = this.host.getPoints();

            this.host.pickPoint(points.getList().get(Math.max(0, Math.min(points.getList().size(), v.intValue()) - 1)).getId());
        });
        this.index.integer().tooltip(UIKeys.FORMS_PATH_POINT);
        this.index.delayedInput();

        this.add = new UIIcon(Icons.ADD, (b) -> this.host.addPoint());
        this.add.tooltip(UIKeys.FORMS_PATH_ADD);
        this.remove = new UIIcon(Icons.REMOVE, (b) -> this.host.removePoint());
        this.remove.tooltip(UIKeys.FORMS_PATH_REMOVE);

        UIIcon reverse = new UIIcon(Icons.REVERSE, (b) -> this.host.reversePoints());

        reverse.tooltip(UIKeys.FORMS_PATH_REVERSE);

        this.row(5).height(20);
        this.add(this.index, this.add, this.remove, reverse);
    }

    @Override
    public void render(UIContext context)
    {
        ValuePathPoints points = this.host.getPoints();

        if (points != null)
        {
            int size = points.getList().size();

            this.index.limit(1D, size, true);

            if (!this.index.isDragging() && !this.index.isFocused())
            {
                this.index.setValue(points.indexOf(this.host.getPoint()) + 1);
            }

            this.add.setEnabled(size < PathPoints.MAX);
            this.remove.setEnabled(size > PathPoints.MIN);
        }

        super.render(context);
    }
}
