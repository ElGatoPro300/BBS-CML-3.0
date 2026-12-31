package mchorse.bbs_mod.forms.path;

/** How the curve of a path goes from point to point. */
public enum PathCurveKind
{
    /** Smooth, and every point is on it. */
    THROUGH("through"),
    /** Smooth, and the points only pull it: just the ends are on it. The one of Mine-imator. */
    ATTRACTED("attracted"),
    STRAIGHT("straight");

    public final String id;

    PathCurveKind(String id)
    {
        this.id = id;
    }

    public static PathCurveKind of(String id)
    {
        for (PathCurveKind kind : values())
        {
            if (kind.id.equals(id))
            {
                return kind;
            }
        }

        return THROUGH;
    }
}
