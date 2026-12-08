package mchorse.bbs_mod.ui.film.toolbar;

import java.util.Locale;

/** Edge of a timeline panel where its toolbar is anchored. */
public enum TimelineToolbarDock
{
    TOP, BOTTOM, LEFT, RIGHT;

    public static TimelineToolbarDock fromId(String id)
    {
        for (TimelineToolbarDock dock : values())
        {
            if (dock.toId().equals(id))
            {
                return dock;
            }
        }

        return BOTTOM;
    }

    public boolean isHorizontal()
    {
        return this == TOP || this == BOTTOM;
    }

    public String toId()
    {
        return this.name().toLowerCase(Locale.ROOT);
    }
}
