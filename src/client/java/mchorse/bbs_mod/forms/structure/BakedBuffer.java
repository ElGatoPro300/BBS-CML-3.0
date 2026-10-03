package mchorse.bbs_mod.forms.structure;

import java.nio.ByteBuffer;

/**
 * BakedBuffer
 *
 * A baked layer's vertex data tightly packed into a
 * POSITION_COLOR_TEXTURE_LIGHT_NORMAL template (32-byte stride).
 */
public record BakedBuffer(ByteBuffer data, int vertexCount)
{
    public static final int STRIDE = 32;
}
