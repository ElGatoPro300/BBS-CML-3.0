package mchorse.bbs_mod.forms.path;

/** How the two handles of a point of a Bezier path work. */
public enum HandleKind
{
    /** Worked out from the points next to it, as the curve that goes through its points does. */
    AUTOMATIC("automatic"),
    /** On one line, each one with its length: no corner. */
    ALIGNED("aligned"),
    /** Each one on its own. */
    FREE("free"),
    /** To the points next to it. */
    VECTOR("vector");

    public final String id;

    HandleKind(String id)
    {
        this.id = id;
    }

    public static HandleKind of(String id)
    {
        for (HandleKind kind : values())
        {
            if (kind.id.equals(id))
            {
                return kind;
            }
        }

        return AUTOMATIC;
    }

    /** Whether the handles come from the points next to it, and are not the ones somebody gave. */
    public boolean isDerived()
    {
        return this == AUTOMATIC || this == VECTOR;
    }

    /** What it becomes when one of its handles is moved by hand. */
    public HandleKind toMoved()
    {
        return this == AUTOMATIC ? ALIGNED : this == VECTOR ? FREE : this;
    }

    public HandleKind next()
    {
        return values()[(this.ordinal() + 1) % values().length];
    }
}
