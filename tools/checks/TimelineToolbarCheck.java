import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.ui.ValueTimelineToolbarDocks;
import mchorse.bbs_mod.ui.film.toolbar.TimelineToolbarDock;
import mchorse.bbs_mod.ui.film.toolbar.TimelineToolbarLayout;
import mchorse.bbs_mod.ui.film.toolbar.TimelineToolbarLayout.Rect;

/** Checks the geometry of the docked timeline toolbars and the saving of their docks. */
public class TimelineToolbarCheck
{
    private static int failures;

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    private static Rect popup(Rect anchor, TimelineToolbarDock dock)
    {
        return TimelineToolbarLayout.popup(anchor, dock, 80, 60, 400, 300, 8, 1);
    }

    public static void main(String[] args)
    {
        Rect host = new Rect(10, 20, 300, 200);

        for (TimelineToolbarDock dock : TimelineToolbarDock.values())
        {
            Rect bar = TimelineToolbarLayout.bar(host, dock);
            Rect content = TimelineToolbarLayout.content(host, dock);

            check(bar.w() * bar.h() + content.w() * content.h() == host.w() * host.h(), "bar and content fill the host: " + dock);
            check(!content.contains(bar.x(), bar.y()), "content does not start under the bar: " + dock);
            check(TimelineToolbarDock.fromId(dock.toId()) == dock, "id round trip: " + dock);
        }

        check(TimelineToolbarDock.fromId(null) == TimelineToolbarDock.BOTTOM && TimelineToolbarDock.fromId("x") == TimelineToolbarDock.BOTTOM, "unknown ids fall back to the bottom");
        check(TimelineToolbarLayout.content(new Rect(0, 0, 5, 5), TimelineToolbarDock.LEFT).w() == 0, "a tiny host has no negative size");

        check(TimelineToolbarLayout.dropDock(host, TimelineToolbarDock.BOTTOM, 160, 25) == TimelineToolbarDock.TOP, "drop on the top strip");
        check(TimelineToolbarLayout.dropDock(host, TimelineToolbarDock.BOTTOM, 305, 120) == TimelineToolbarDock.RIGHT, "drop on the right strip");
        check(TimelineToolbarLayout.dropDock(host, TimelineToolbarDock.LEFT, 12, 22) == TimelineToolbarDock.LEFT, "the current edge wins a corner");
        check(TimelineToolbarLayout.dropDock(host, TimelineToolbarDock.BOTTOM, -50, 120) == TimelineToolbarDock.LEFT, "outside the host, the nearest edge");

        /* Popups open away from the dock, flip when they do not fit and stay on screen */
        Rect section = new Rect(100, 200, 20, 20);

        check(popup(section, TimelineToolbarDock.BOTTOM).y() == 139, "above a bottom bar");
        check(popup(section, TimelineToolbarDock.TOP).y() == 221, "below a top bar");
        check(popup(section, TimelineToolbarDock.LEFT).x() == 121, "right of a left bar");
        check(popup(section, TimelineToolbarDock.RIGHT).x() == 19, "left of a right bar");
        check(popup(new Rect(100, 10, 20, 20), TimelineToolbarDock.BOTTOM).y() == 31, "no room above: below");
        check(popup(new Rect(370, 200, 20, 20), TimelineToolbarDock.LEFT).x() == 289, "no room on the right: flipped");

        Rect crowded = popup(new Rect(390, 280, 20, 20), TimelineToolbarDock.TOP);

        check(crowded.x() + crowded.w() <= 392 && crowded.y() + crowded.h() <= 292, "a popup never leaves the screen");

        ValueTimelineToolbarDocks docks = new ValueTimelineToolbarDocks("docks");

        check(docks.getDock(ValueTimelineToolbarDocks.REPLAY) == TimelineToolbarDock.BOTTOM, "bottom by default");
        docks.setDock(ValueTimelineToolbarDocks.REPLAY, TimelineToolbarDock.LEFT);

        ValueTimelineToolbarDocks loaded = new ValueTimelineToolbarDocks("docks");

        loaded.fromData(docks.toData());
        check(loaded.getDock(ValueTimelineToolbarDocks.REPLAY) == TimelineToolbarDock.LEFT, "a dock survives saving and loading");
        check(loaded.getDock(ValueTimelineToolbarDocks.CAMERA) == TimelineToolbarDock.BOTTOM, "other panels keep the default");
        loaded.fromData(new MapType());
        check(loaded.getDock(ValueTimelineToolbarDocks.REPLAY) == TimelineToolbarDock.BOTTOM, "loading replaces what was there");

        docks.reset();
        check(docks.getDock(ValueTimelineToolbarDocks.REPLAY) == TimelineToolbarDock.BOTTOM, "a layout reset docks every bar at the bottom");
        docks.apply(loaded.toData());
        check(docks.getDock(ValueTimelineToolbarDocks.REPLAY) == TimelineToolbarDock.BOTTOM, "a preset replaces the docks");

        System.out.println(failures == 0 ? "OK" : failures + " failures");
        System.exit(failures == 0 ? 0 : 1);
    }
}
