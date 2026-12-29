package mchorse.bbs_mod.forms.structure;

import net.minecraft.client.renderer.chunk.ChunkSectionLayer;

import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

import java.nio.ByteBuffer;

/** The faces of the blocks of a structure that are drawn with one layer of the terrain. */
record BakedLayer(ChunkSectionLayer layer, ByteBuffer data, int vertexCount)
{
    boolean isTranslucent()
    {
        return this.layer.translucent();
    }

    PrimitiveTopology drawMode()
    {
        return this.layer.pipeline(false, false, false, false, null, false).getPrimitiveTopology();
    }
}
