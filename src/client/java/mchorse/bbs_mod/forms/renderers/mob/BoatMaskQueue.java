package mchorse.bbs_mod.forms.renderers.mob;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;

import com.mojang.blaze3d.systems.RenderSystem;

/**
 * Holds the water masks of the boats of a film until every form of the frame is drawn. A boat draws a plane that only writes
 * depth, to keep the water out of it: drawn at once it would cut off the riders that are drawn after it (their legs are
 * below the plane), drawn last it only hides the water, which comes after the forms.
 */
public final class BoatMaskQueue
{
    private static final int SIZE = 4096;

    private static boolean active;
    private static BufferBuilder builder;
    private static RenderLayer layer;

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

        RenderLayer held = layer;
        BufferBuilder heldBuilder = builder;

        builder = null;
        layer = null;

        /* The layer ends the builder and draws it, as the game does with a layer it holds */
        held.draw(heldBuilder, RenderSystem.getVertexSorting());
    }

    /** Where the mask of a boat goes: held when a film is drawing its forms, the buffer of the provider otherwise. */
    public static VertexConsumer consumer(RenderLayer maskLayer, VertexConsumerProvider base)
    {
        if (!active)
        {
            return base.getBuffer(maskLayer);
        }

        if (builder == null)
        {
            layer = maskLayer;
            builder = new BufferBuilder(SIZE);
            builder.begin(maskLayer.getDrawMode(), maskLayer.getVertexFormat());
        }

        return builder;
    }
}
