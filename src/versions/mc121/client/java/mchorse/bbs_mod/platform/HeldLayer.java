package mchorse.bbs_mod.platform;

import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** A buffer of its own for a layer, that is drawn when it is asked to and not with the ones of the game. */
public final class HeldLayer
{
    private final RenderType layer;
    private final ByteBufferBuilder allocator;
    private final BufferBuilder builder;

    public HeldLayer(RenderType layer, int size)
    {
        this.layer = layer;
        this.allocator = new ByteBufferBuilder(size);
        this.builder = new BufferBuilder(this.allocator, layer.mode(), layer.format());
    }

    public VertexConsumer getBuffer()
    {
        return this.builder;
    }

    /** Draws what it has; it cannot be used after it. */
    public void draw()
    {
        MeshData built = this.builder.build();

        if (built != null)
        {
            this.layer.draw(built);
        }

        this.allocator.close();
    }
}
