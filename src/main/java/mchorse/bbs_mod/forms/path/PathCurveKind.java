package mchorse.bbs_mod.forms.path;

/** How the curve of a path goes from point to point. */
public enum PathCurveKind
{
    /** Smooth, and every point is on it. */
    THROUGH("through"),
    /** As the handles of its points say ({@link PathHandles}), and every point is on it. Next to the two that it keeps the shape of. */
    BEZIER("bezier"),
    STRAIGHT("straight"),
    /** Smooth, and the points only pull it: just the ends are on it. The one of Mine-imator. */
    ATTRACTED("attracted");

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
