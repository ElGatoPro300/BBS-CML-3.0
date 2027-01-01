package mchorse.bbs_mod.platform;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

/** The elements of the vertices of the game, and where they are in a format. */
public final class VertexElements
{
    public static final VertexFormatElement POSITION = DefaultVertexFormat.ELEMENT_POSITION;
    public static final VertexFormatElement COLOR = DefaultVertexFormat.ELEMENT_COLOR;
    public static final VertexFormatElement UV0 = DefaultVertexFormat.ELEMENT_UV0;
    public static final VertexFormatElement UV1 = DefaultVertexFormat.ELEMENT_UV1;
    public static final VertexFormatElement UV2 = DefaultVertexFormat.ELEMENT_UV2;
    public static final VertexFormatElement NORMAL = DefaultVertexFormat.ELEMENT_NORMAL;

    private VertexElements()
    {}

    public static boolean has(VertexFormat format, VertexFormatElement element)
    {
        return format.getElements().contains(element);
    }

    /** @return the byte where the element of a vertex begins, or -1 when the format does not have it */
    public static int offset(VertexFormat format, VertexFormatElement element)
    {
        int offset = 0;

        for (VertexFormatElement each : format.getElements())
        {
            if (each.equals(element))
            {
                return offset;
            }

            offset += each.getByteSize();
        }

        return -1;
    }

    /** Whether they are the same format. Before 1.21 two with the same elements in another order are equal too, so only one that is the same object is. */
    public static boolean isSame(VertexFormat a, VertexFormat b)
    {
        return a == b;
    }
}
