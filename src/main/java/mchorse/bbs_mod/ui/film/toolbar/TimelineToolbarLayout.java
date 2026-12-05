package mchorse.bbs_mod.ui.film.toolbar;

/** Geometry of a docked timeline toolbar: where the bar and the content go, and which edge a drag points at. */
public final class TimelineToolbarLayout
{
    /** Height of a horizontal bar and width of a vertical one. */
    public static final int THICKNESS = 20;

    private TimelineToolbarLayout()
    {}

    /** The strip of the host that the toolbar covers on the given edge; also the drop zone of that edge. */
    public static Rect bar(Rect host, TimelineToolbarDock dock)
    {
        return switch (dock)
        {
            case TOP -> new Rect(host.x(), host.y(), host.w(), THICKNESS);
            case BOTTOM -> new Rect(host.x(), host.y() + host.h() - THICKNESS, host.w(), THICKNESS);
            case LEFT -> new Rect(host.x(), host.y(), THICKNESS, host.h());
            case RIGHT -> new Rect(host.x() + host.w() - THICKNESS, host.y(), THICKNESS, host.h());
        };
    }

    /** What is left of the host for its content. */
    public static Rect content(Rect host, TimelineToolbarDock dock)
    {
        int w = Math.max(0, host.w() - (dock.isHorizontal() ? 0 : THICKNESS));
        int h = Math.max(0, host.h() - (dock.isHorizontal() ? THICKNESS : 0));
        int x = host.x() + (dock == TimelineToolbarDock.LEFT ? THICKNESS : 0);
        int y = host.y() + (dock == TimelineToolbarDock.TOP ? THICKNESS : 0);

        return new Rect(x, y, w, h);
    }

    /**
     * Edge where a toolbar dragged to the pointer would be dropped. Zones that contain the pointer win, the current
     * edge first among them, so crossing a corner does not make the preview jump.
     */
    public static TimelineToolbarDock dropDock(Rect host, TimelineToolbarDock current, int mouseX, int mouseY)
    {
        if (bar(host, current).contains(mouseX, mouseY))
        {
            return current;
        }

        TimelineToolbarDock nearest = current;
        double nearestDistance = Double.MAX_VALUE;

        /* A zone that contains the pointer is at distance zero, so it wins over every other one */
        for (TimelineToolbarDock dock : TimelineToolbarDock.values())
        {
            double distance = bar(host, dock).distance(mouseX, mouseY);

            if (distance < nearestDistance)
            {
                nearest = dock;
                nearestDistance = distance;
            }
        }

        return nearest;
    }

    public record Rect(int x, int y, int w, int h)
    {
        public boolean contains(int px, int py)
        {
            return px >= this.x && px < this.x + this.w && py >= this.y && py < this.y + this.h;
        }

        /** Distance from a point to the rectangle, zero inside it. */
        public double distance(int px, int py)
        {
            int dx = Math.max(0, Math.max(this.x - px, px - (this.x + this.w)));
            int dy = Math.max(0, Math.max(this.y - py, py - (this.y + this.h)));

            return Math.sqrt((double) dx * dx + (double) dy * dy);
        }
    }
}
