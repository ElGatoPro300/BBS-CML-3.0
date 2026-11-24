package mchorse.bbs_mod.modifiers.color.mask;

/** The silhouette of a mask volume. */
public enum ColorMaskShape
{
    BOX("box"),
    ELLIPSOID("ellipsoid"),
    /** Front-facing in the XY plane, apex up, with thickness along Z (as in CML 2). */
    TRIANGLE("triangle"),
    /**
     * The box of the volume with an image on its front face (XY), read as luminance times alpha; the thickness along Z
     * is the one of the box, and the softness fades the edges of the box, as for the other shapes.
     */
    TEXTURE("texture");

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
