package mchorse.bbs_mod.forms.shape;

/** The shapes a form can be, with what each one is made of. Zero-UI. */
public enum ShapeKind
{
    CUBE("cube", false, false, false),
    SPHERE("sphere", true, true, false),
    CYLINDER("cylinder", true, false, true),
    CONE("cone", true, false, true),
    RING("ring", true, true, false),
    PLANE("plane", false, false, false);

    public final String id;
    /** Whether it goes around, so its detail matters. */
    public final boolean round;
    /** Whether it also goes around the other way. */
    public final boolean ringed;
    /** Whether it has ends that can be left out. */
    public final boolean ended;

    /** @return the kind with that id, or a cube when it is unknown */
    public static ShapeKind fromId(String id)
    {
        for (ShapeKind kind : values())
        {
            if (kind.id.equals(id))
            {
                return kind;
            }
        }

        return CUBE;
    }

    ShapeKind(String id, boolean round, boolean ringed, boolean ended)
    {
        this.id = id;
        this.round = round;
        this.ringed = ringed;
        this.ended = ended;
    }

    /** Whether its parts can take a piece of the picture each. */
    public boolean isMappable()
    {
        return this == CUBE || this.ended;
    }
}
