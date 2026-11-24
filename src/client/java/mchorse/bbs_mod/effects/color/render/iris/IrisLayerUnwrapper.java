package mchorse.bbs_mod.effects.color.render.iris;

import net.minecraft.client.render.RenderLayer;

import net.irisshaders.batchedentityrendering.impl.WrappableRenderType;

/**
 * Iris wraps the layers an entity asks for ({@code iris_wrapped:RenderType[...]}) in a layer of its own, which is not made of phases, so the texture of the layer cannot be read from the
 * wrapper. This gives the layer the game made. Only to be called with Iris loaded (the class of the interface is Iris').
 */
public final class IrisLayerUnwrapper
{
    private IrisLayerUnwrapper()
    {}

    /** @return the layer the game made, however many wrappers of Iris are around it */
    public static RenderLayer unwrap(RenderLayer layer)
    {
        RenderLayer current = layer;

        for (int depth = 0; depth < 8 && current instanceof WrappableRenderType wrapped; depth++)
        {
            RenderLayer inner = wrapped.unwrap();

            if (inner == null || inner == current)
            {
                break;
            }

            current = inner;
        }

        return current;
    }
}
