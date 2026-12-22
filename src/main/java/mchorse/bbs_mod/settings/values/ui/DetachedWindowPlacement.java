package mchorse.bbs_mod.settings.values.ui;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.List;

/**
 * Where the window of a detached panel was on the desktop, in the coordinates all the monitors share.
 * The bounds are always the ones of the normal size, also for a maximized window.
 *
 * @param open whether the window comes back by itself; a window the user closed only keeps its place
 */
public record DetachedWindowPlacement(Bounds bounds, boolean maximized, boolean open)
{
    private static final int MIN_WIDTH = 200;
    private static final int MIN_HEIGHT = 120;

    /** How much of the top of a window has to be on a monitor for the user to be able to drag it. */
    private static final int GRIP_WIDTH = 80;
    private static final int GRIP_HEIGHT = 40;

    /** A window or the work area of a monitor. */
    public record Bounds(int x, int y, int w, int h)
    {
        private boolean contains(int x, int y)
        {
            return x >= this.x && x < this.x + this.w && y >= this.y && y < this.y + this.h;
        }

        private boolean containsCenterOf(Bounds other)
        {
            return this.contains(other.x + other.w / 2, other.y + other.h / 2);
        }

        private boolean canReach(Bounds window)
        {
            int visible = Math.min(this.x + this.w, window.x + window.w) - Math.max(this.x, window.x);

            return visible >= GRIP_WIDTH && window.y >= this.y && window.y + GRIP_HEIGHT <= this.y + this.h;
        }

        private Bounds centeredIn(Bounds area)
        {
            int w = Math.min(this.w, area.w);
            int h = Math.min(this.h, area.h);

            return new Bounds(area.x + (area.w - w) / 2, area.y + (area.h - h) / 2, w, h);
        }
    }

    public DetachedWindowPlacement
    {
        bounds = new Bounds(bounds.x, bounds.y, Math.max(MIN_WIDTH, bounds.w), Math.max(MIN_HEIGHT, bounds.h));
    }

    public DetachedWindowPlacement withOpen(boolean open)
    {
        return new DetachedWindowPlacement(this.bounds, this.maximized, open);
    }

    /** The same placement when it can be reached on these monitors, or in the middle of the first one. */
    public DetachedWindowPlacement fit(List<Bounds> monitors)
    {
        if (monitors.isEmpty() || monitors.stream().anyMatch(monitor -> monitor.canReach(this.bounds)))
        {
            return this;
        }

        return new DetachedWindowPlacement(this.bounds.centeredIn(monitors.get(0)), this.maximized, this.open);
    }

    /**
     * A maximized window can be sent to another monitor without going through its normal size: moves the
     * normal bounds to the monitor where the window really is, so it is maximized there again.
     */
    public DetachedWindowPlacement follow(Bounds current, List<Bounds> monitors)
    {
        for (Bounds monitor : monitors)
        {
            if (monitor.containsCenterOf(current) && !monitor.containsCenterOf(this.bounds))
            {
                return new DetachedWindowPlacement(this.bounds.centeredIn(monitor), this.maximized, this.open);
            }
        }

        return this;
    }

    public MapType toData()
    {
        MapType map = new MapType();

        map.putInt("x", this.bounds.x);
        map.putInt("y", this.bounds.y);
        map.putInt("w", this.bounds.w);
        map.putInt("h", this.bounds.h);
        map.putBool("maximized", this.maximized);
        map.putBool("open", this.open);

        return map;
    }

    /** Reads a placement, returning {@code null} when the data is missing or malformed. */
    public static DetachedWindowPlacement fromData(BaseType data)
    {
        if (data == null || !data.isMap())
        {
            return null;
        }

        MapType map = data.asMap();

        if (map.getInt("w") <= 0 || map.getInt("h") <= 0)
        {
            return null;
        }

        return new DetachedWindowPlacement(new Bounds(map.getInt("x"), map.getInt("y"), map.getInt("w"), map.getInt("h")),
            map.getBool("maximized"), map.getBool("open"));
    }
}
