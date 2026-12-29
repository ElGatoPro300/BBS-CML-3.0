package mchorse.bbs_mod.client.rendering;

import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormatElement;

/** Where the elements of a vertex are, which the formats of 1.20.4 keep for themselves. */
public final class VertexOffsets
{
    /** @return the byte where an element of a vertex begins, or -1 when the format does not have it */
    public static int of(VertexFormat format, VertexFormatElement element)
    {
        int offset = 0;

        for (VertexFormatElement each : format.getElements())
        {
            if (each.equals(element))
            {
                return offset;
            }

            offset += each.getByteLength();
        }

        return -1;
    }

    private VertexOffsets()
    {}
}
