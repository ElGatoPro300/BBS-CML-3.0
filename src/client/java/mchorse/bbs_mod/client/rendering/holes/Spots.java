package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.modifiers.geometry.mesh.HolePicture;

/** Where the vertices of a quad are on a {@link HolePage}, as they are told in the place of the overlay, or of the light of a text. */
public final class Spots
{
    private static final int PLACE = 0x3FFF;
    /** A real overlay and a real light are under it, and no quad is on the texels a page keeps for them. */
    private static final int REAL = HolePicture.SOLID * HolePicture.PARTS;

    private final HolePage.Tile tile;
    private final int group;

    /** @return whether one half of an overlay with the other one is a place on a page, and not a real one */
    public static boolean isSpot(int u, int v)
    {
        return (u & PLACE) >= REAL || (v & PLACE) >= REAL;
    }

    /** @return which one of the groups of its batch a place is of */
    public static int groupOf(int u, int v)
    {
        return u >> HolePicture.GROUP_BIT & 3 | (v >> HolePicture.GROUP_BIT & 3) << 2;
    }

    /** @return one half of a place with the bits of another group, as {@link HoleBatch#take} gives them */
    public static int regroup(int half, int bits)
    {
        return half & PLACE | bits;
    }

    Spots(HolePage.Tile tile, int group)
    {
        this.tile = tile;
        this.group = group;
    }

    /** @param weights how much of each corner of the quad the vertex is */
    public int at(float[] weights)
    {
        return this.tile.spot(weights[1] + weights[2], weights[2] + weights[3]) | this.group;
    }
}
