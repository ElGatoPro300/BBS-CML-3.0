package mchorse.bbs_mod.platform;

import com.mojang.blaze3d.vertex.VertexFormat;

/** The elements of the vertices of the game, and where they are in a format. From 26.2 each format names its own. */
public final class VertexElements
{
    public static final String POSITION = "Position";
    public static final String COLOR = "Color";
    public static final String UV0 = "UV0";
    public static final String UV1 = "UV1";
    public static final String UV2 = "UV2";
    public static final String NORMAL = "Normal";

    private VertexElements()
    {}

    public static boolean has(VertexFormat format, String element)
    {
        return format.contains(element);
    }

    /** @return the byte where the element of a vertex begins, or -1 when the format does not have it */
    public static int offset(VertexFormat format, String element)
    {
        return format.contains(element) ? format.getElement(element).offset() : -1;
    }

    /** Whether they are the same format. Before 1.21 two with the same elements in another order are equal too, so only one that is the same object is. */
    public static boolean isSame(VertexFormat a, VertexFormat b)
    {
        return a.equals(b);
    }
}
