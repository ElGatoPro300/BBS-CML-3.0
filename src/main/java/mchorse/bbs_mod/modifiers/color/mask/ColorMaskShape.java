package mchorse.bbs_mod.modifiers.color.mask;

/** The silhouette of a mask volume. */
public enum ColorMaskShape
{
    BOX("box"),
    ELLIPSOID("ellipsoid"),
    /** Front-facing in the XY plane, apex up, with thickness along Z (as in CML 2). */
    TRIANGLE("triangle");

    public final String id;

    ColorMaskShape(String id)
    {
        this.id = id;
    }

    /** @return the shape with that id, or {@link #BOX} when it is unknown */
    public static ColorMaskShape fromId(String id)
    {
        for (ColorMaskShape shape : values())
        {
            if (shape.id.equals(id))
            {
                return shape;
            }
        }

        return BOX;
    }
}
