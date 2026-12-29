package mchorse.bbs_mod.forms.structure;

import net.minecraft.client.render.BlockRenderLayer;

import com.mojang.blaze3d.vertex.VertexFormat;

import java.nio.ByteBuffer;

/** The faces of the blocks of a structure that are drawn with one layer of the terrain. */
record BakedLayer(BlockRenderLayer layer, ByteBuffer data, int vertexCount)
{
    boolean isTranslucent()
    {
        return this.layer.isTranslucent();
    }

    VertexFormat.DrawMode drawMode()
    {
        return this.layer.getPipeline().getVertexFormatMode();
    }
}
