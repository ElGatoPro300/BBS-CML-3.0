package mchorse.bbs_mod.forms.structure;

import net.minecraft.client.renderer.rendertype.RenderType;

import java.nio.ByteBuffer;

/** The faces of the blocks of a structure that are drawn with one layer of the terrain. */
record BakedLayer(RenderType layer, ByteBuffer data, int vertexCount)
{
    static boolean isTranslucent(RenderType layer)
    {
        return layer == RenderType.translucent() || layer == RenderType.tripwire();
    }

    boolean isTranslucent()
    {
        return isTranslucent(this.layer);
    }
}
