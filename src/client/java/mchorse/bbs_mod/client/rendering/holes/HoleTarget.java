package mchorse.bbs_mod.client.rendering.holes;

import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * Where some quads are written to, for them to have their holes there. Whoever gives a buffer notes it, as what is between that and who moves the quads only knows of the buffer. Render thread only.
 *
 * @param layer what it is drawn with, or {@code null} for something whose program is known to take the holes
 * @param batch the one of what keeps the quads to draw them later, or {@code null} for the buffer of the layer
 */
public record HoleTarget(RenderType layer, HoleBatch batch)
{
    private static HoleTarget last;

    public static void note(RenderType layer, HoleBatch batch)
    {
        last = new HoleTarget(layer, batch);
    }

    /** @return the one of the buffer that was given last, or {@code null} for one that was not noted. It is forgotten */
    public static HoleTarget take()
    {
        HoleTarget taken = last;

        last = null;

        return taken;
    }

    public HoleBatch.Lane lane()
    {
        return this.layer == null ? HoleBatch.Lane.HOLED : HoleBatch.laneOf(this.layer);
    }

    /** Whether all the vertices need an overlay, although it is not one: the game says none for these. */
    public boolean needsPlace()
    {
        return this.layer != null && PlacedFormats.isPlaced(this.layer.format());
    }

    /** Only asked for once there is something to write in it. */
    public HoleBatch open()
    {
        return this.batch == null ? HoleBatch.of(this.layer) : this.batch;
    }
}
