package mchorse.bbs_mod.forms.structure;

import net.minecraft.client.renderer.chunk.ChunkSectionLayer;

import com.mojang.blaze3d.vertex.VertexFormat;

import java.nio.ByteBuffer;

/** The faces of the blocks of a structure that are drawn with one layer of the terrain. */
record BakedLayer(ChunkSectionLayer layer, ByteBuffer data, int vertexCount)
{
    boolean isTranslucent()
    {
        return this.layer.translucent();
    }

    VertexFormat.Mode drawMode()
    {
        return this.layer.pipeline(false, false, false, false, null, false).getPrimitiveTopology();
    }
}
