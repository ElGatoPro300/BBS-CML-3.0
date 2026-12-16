package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.graphics.RenderPipelineUtils;

import mchorse.bbs_mod.client.render.MultiBufferSource;
import mchorse.bbs_mod.graphics.ImmediateDraw;

import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Holds the water masks of the boats of a film until every form of the frame is drawn. A boat draws a plane that only writes
 * depth, to keep the water out of it: drawn at once it would cut off the riders that are drawn after it (their legs are
 * below the plane), drawn last it only hides the water, which comes after the forms.
 */
public final class BoatMaskQueue
{
    private static final int SIZE = 4096;

    private static boolean active;
    private static ByteBufferBuilder allocator;
    private static BufferBuilder builder;
    private static RenderType layer;

    private BoatMaskQueue()
    {}

    /** Starts holding the masks: whoever draws the forms of the frame calls {@link #flush} when it is done with all of them. */
    public static void begin()
    {
        active = true;
    }

    /** Draws the masks that were held and goes back to drawing them at once. */
    public static void flush()
    {
        active = false;

        if (builder == null)
        {
            return;
        }

        MeshData built = builder.build();
        RenderType held = layer;

        builder = null;
        layer = null;

        if (built != null)
        {
            ImmediateDraw.draw(built, RenderPipelineUtils.pipeline(held));
        }

        allocator.close();
        allocator = null;
    }

    /** Where the mask of a boat goes: held when a film is drawing its forms, the buffer of the provider otherwise. */
    public static VertexConsumer consumer(RenderType maskLayer, MultiBufferSource base)
    {
        if (!active)
        {
            return base.getBuffer(maskLayer);
        }

        if (builder == null)
        {
            allocator = new ByteBufferBuilder(SIZE);
            layer = maskLayer;
            builder = new BufferBuilder(allocator, maskLayer.primitiveTopology(), maskLayer.format());
        }

        return builder;
    }
}
