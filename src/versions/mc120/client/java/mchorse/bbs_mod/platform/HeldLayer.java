package mchorse.bbs_mod.platform;

import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** A buffer of its own for a layer, that is drawn when it is asked to and not with the ones of the game. */
public final class HeldLayer
{
    private final RenderType layer;
    private final BufferBuilder builder;

    public HeldLayer(RenderType layer, int size)
    {
        this.layer = layer;
        this.builder = new BufferBuilder(size);
        this.builder.begin(layer.mode(), layer.format());
    }

    public VertexConsumer getBuffer()
    {
        return this.builder;
    }

    /** Draws what it has; it cannot be used after it. */
    public void draw()
    {
        /* The layer ends the builder and draws it, as the game does with a layer it holds */
        this.layer.end(this.builder, RenderSystem.getVertexSorting());
    }
}
