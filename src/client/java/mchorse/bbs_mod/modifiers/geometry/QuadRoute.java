package mchorse.bbs_mod.modifiers.geometry;

import net.minecraft.client.render.VertexConsumer;

/** Says what is done to each quad that is written, when it is whole: something that is drawn by its parts changes it from one to the next. Render thread only. */
public interface QuadRoute
{
    /** @return what is done to the points of the quad, or {@code null} for nothing */
    GeometryStream stream();

    /**
     * @param buffer what the quad was written to
     * @return what it goes to
     */
    default VertexConsumer target(VertexConsumer buffer)
    {
        return buffer;
    }
}
