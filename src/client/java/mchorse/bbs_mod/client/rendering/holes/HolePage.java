package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryQuads;
import mchorse.bbs_mod.modifiers.geometry.mesh.HolePicture;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * The pictures of the holes of the quads the game writes one by one, whatever they are of, in one texture: so everything that goes into one buffer can have holes. Each quad is found again by where it
 * is at rest. A page is only added to; when it is full, the next draws start another one, and the ones that wait in a queue go on with it. Render thread only.
 */
final class HolePage
{
    /** Texels along a side. A place on it leaves two bits free in each half of the overlay ({@link HoleSourcePatch}). */
    static final int SIDE = 1024;
    /** The first texels say that nothing is left out: a quad with its real overlay, or its real light, is there. */
    static final int SOLID = 16;
    private static final int CHANNELS = 4;

    private static HolePage current;

    private final HoleTexture texture = new HoleTexture(SIDE, SIDE);
    private final Map<GeometryKey, Map<GeometryQuads.Place, Tile>> tiles = new HashMap<>();
    /** The page before this one, whose pictures do not have to be made again. */
    private HolePage former;
    /** For each height of a tile, where the next one goes: the ones that are as tall share a row. */
    private final int[] left = new int[SIDE + 1];
    private final int[] top = new int[SIDE + 1];
    private int bottom = SOLID;
    private boolean full;

    /** Where the picture of a quad is on the page. */
    record Tile(HolePicture picture, int left, int top)
    {
        /** As {@link HolePicture#spot}, on the page. */
        int spot(float s, float t)
        {
            return this.picture.spot(0, s, t) + (this.left * HolePicture.PARTS | this.top * HolePicture.PARTS << 16);
        }
    }

    static HolePage current()
    {
        if (current == null || current.full)
        {
            HolePage former = current;

            current = new HolePage();
            current.former = former;

            if (former != null)
            {
                former.former = null;
            }
        }

        return current;
    }

    private HolePage()
    {
        short[] solid = new short[SOLID * SOLID * CHANNELS];

        Arrays.fill(solid, (short) 0xFFFF);
        this.texture.write(0, 0, SOLID, SOLID, solid);
        Arrays.fill(this.left, SIDE);
    }

    HoleTexture texture()
    {
        return this.texture;
    }

    private Tile find(GeometryKey key, GeometryQuads.Place place)
    {
        Map<GeometryQuads.Place, Tile> known = this.tiles.get(key);

        return known == null ? null : known.get(place);
    }

    /** @return the one of the quad that was set, or {@code null} when there is no room for it */
    Tile of(GeometryQuads.Apart quads)
    {
        GeometryQuads.Place place = quads.place();
        Tile tile = this.find(quads.key(), place);

        if (tile != null || this.full)
        {
            return tile;
        }

        Tile former = this.former == null ? null : this.former.find(quads.key(), place);

        tile = this.add(former == null ? quads.picture() : former.picture());

        if (tile != null)
        {
            this.tiles.computeIfAbsent(quads.key(), (key) -> new HashMap<>()).put(place, tile);
        }

        return tile;
    }

    private Tile add(HolePicture picture)
    {
        int across = picture.across(0);
        int down = picture.height();

        if (across >= SIDE || down >= SIDE - SOLID)
        {
            return null;
        }

        if (this.left[down] + across >= SIDE)
        {
            if (this.bottom + down >= SIDE)
            {
                this.full = true;

                return null;
            }

            this.left[down] = 0;
            this.top[down] = this.bottom;
            this.bottom += down;
        }

        Tile tile = new Tile(picture, this.left[down], this.top[down]);
        short[] texels = new short[across * down * CHANNELS];

        for (int row = 0; row < down; row++)
        {
            System.arraycopy(picture.texels(), row * picture.width() * CHANNELS, texels, row * across * CHANNELS, across * CHANNELS);
        }

        this.texture.write(tile.left(), tile.top(), across, down, texels);
        this.left[down] += across;

        return tile;
    }
}
