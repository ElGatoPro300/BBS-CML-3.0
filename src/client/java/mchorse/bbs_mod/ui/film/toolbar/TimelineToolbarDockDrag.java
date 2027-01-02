package mchorse.bbs_mod.ui.film.toolbar;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.Consumer;

/**
 * The handle at the end of a toolbar and the dragging it starts: while it goes on, the edges of the timeline are drawn
 * as drop zones, and releasing the button docks the bar to the highlighted one.
 */
class TimelineToolbarDockDrag
{
    private static final int HANDLE = 12;
    private static final int GAP = 4;
    /** Room the handle and its separator take at the end of the bar. */
    static final int RESERVED = HANDLE + GAP + 1;

    private final UIElement toolbar;
    private final Area handle = new Area();
    private Consumer<TimelineToolbarDock> onDock;
    private boolean dragging;

    TimelineToolbarDockDrag(UIElement toolbar)
    {
        this.toolbar = toolbar;
    }

    void setListener(Consumer<TimelineToolbarDock> onDock)
    {
        this.onDock = onDock;
    }

    boolean isDragging()
    {
        return this.dragging;
    }

    boolean isOnHandle(int x, int y)
    {
        return this.handle.isInside(x, y);
    }

    /** The toolbars of the film editor are as locked as its panels; elsewhere there is nothing to lock them. */
    boolean isLocked()
    {
        UIFilmPanel film = this.toolbar.getParent(UIFilmPanel.class);

        return film != null && film.isLayoutLocked();
    }

    void start()
    {
        this.dragging = !this.isLocked();
    }

    void cancel()
    {
        this.dragging = false;
    }

    void layout(TimelineToolbarDock dock)
    {
        Area a = this.toolbar.area;
        int margin = TimelineToolbarStyle.BAR_PADDING;

        if (dock.isHorizontal())
        {
            this.handle.set(a.ex() - margin - HANDLE, a.y + (a.h - HANDLE) / 2, HANDLE, HANDLE);
        }
        else
        {
            this.handle.set(a.x + (a.w - HANDLE) / 2, a.ey() - margin - HANDLE, HANDLE, HANDLE);
        }
    }

    void renderHandle(UIContext context, TimelineToolbarDock dock)
    {
        Area h = this.handle;
        boolean locked = this.isLocked();
        int border = BBSSettings.surfaceOutline();

        if (dock.isHorizontal())
        {
            context.batcher.box(h.x - GAP - 1, this.toolbar.area.y + 3, h.x - GAP, this.toolbar.area.ey() - 3, border);
        }
        else
        {
            context.batcher.box(this.toolbar.area.x + 3, h.y - GAP - 1, this.toolbar.area.ex() - 3, h.y - GAP, border);
        }

        if (!locked && (this.dragging || h.isInside(context)))
        {
            h.render(context.batcher, BBSSettings.primaryColor(Colors.A50));
        }

        context.batcher.icon(Icons.ALL_DIRECTIONS, locked ? Colors.DARK_GRAY : Colors.WHITE, h.mx(), h.my(), 0.5F, 0.5F);
    }

    /** Draws the drop zones over the timeline, and ends the drag once the button is up. */
    void update(UIContext context, TimelineToolbarDock current)
    {
        UIElement owner = this.toolbar.getParent();

        if (!this.dragging || owner == null)
        {
            return;
        }

        TimelineToolbarLayout.Rect host = new TimelineToolbarLayout.Rect(owner.area.x, owner.area.y, owner.area.w, owner.area.h);
        TimelineToolbarDock target = TimelineToolbarLayout.dropDock(host, current, context.mouseX, context.mouseY);

        if (!Window.isMouseButtonPressed(InputCodes.MOUSE_BUTTON_LEFT))
        {
            this.dragging = false;

            if (target != current && this.onDock != null)
            {
                this.onDock.accept(target);
            }

            return;
        }

        for (TimelineToolbarDock dock : TimelineToolbarDock.values())
        {
            TimelineToolbarLayout.Rect zone = TimelineToolbarLayout.bar(host, dock);
            boolean hovered = dock == target;

            context.batcher.box(zone.x(), zone.y(), zone.x() + zone.w(), zone.y() + zone.h(), BBSSettings.primaryColor(hovered ? Colors.A75 : Colors.A25));
            context.batcher.outline(zone.x(), zone.y(), zone.x() + zone.w(), zone.y() + zone.h(), BBSSettings.primaryColor(Colors.A100), 2);
        }

        context.requestCursor(InputCodes.HAND_CURSOR);
    }
}
