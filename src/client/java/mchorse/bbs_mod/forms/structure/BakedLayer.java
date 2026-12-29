package mchorse.bbs_mod.forms.structure;

import net.minecraft.client.render.RenderLayer;

import java.nio.ByteBuffer;

/** The faces of the blocks of a structure that are drawn with one layer of the terrain. */
record BakedLayer(RenderLayer layer, ByteBuffer data, int vertexCount)
{
    static boolean isTranslucent(RenderLayer layer)
    {
        return layer == RenderLayer.getTranslucent() || layer == RenderLayer.getTripwire();
    }

    boolean isTranslucent()
    {
        return isTranslucent(this.layer);
    }
}
