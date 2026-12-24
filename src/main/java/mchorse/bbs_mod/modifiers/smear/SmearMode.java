package mchorse.bbs_mod.modifiers.smear;

/** How a Smear Frames stretches a piece. */
public enum SmearMode
{
    /** The whole piece along one direction (default). */
    SIMPLE("simple"),
    /** Each point along the way it came. A form whose points cannot be moved does the other one. */
    CURVED("curved");

    public final String id;

    /** @return the mode with that id, or {@link #SIMPLE} when it is unknown */
    public static SmearMode fromId(String id)
    {
        for (SmearMode mode : values())
        {
            if (mode.id.equals(id))
            {
                return mode;
            }
        }

        return SIMPLE;
    }

    SmearMode(String id)
    {
        this.id = id;
    }
}
