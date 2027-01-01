package mchorse.bbs_mod.modifiers.constraint;

/** How something looks at its target. */
public enum LookAtWay
{
    /** Turns to it with a side as far up as it can. */
    UP("up"),
    /** Turns to it as little as it can, without rolling. */
    LEAST("least"),
    /** Turns only around one of its axes, as a door or a compass. */
    AXIS("axis"),
    /** Does not turn: it slides to the side the target is at, as a flat eye does over a face. */
    SLIDE("slide");

    public final String id;

    LookAtWay(String id)
    {
        this.id = id;
    }

    public static LookAtWay of(String id)
    {
        for (LookAtWay way : values())
        {
            if (way.id.equals(id))
            {
                return way;
            }
        }

        return UP;
    }
}
