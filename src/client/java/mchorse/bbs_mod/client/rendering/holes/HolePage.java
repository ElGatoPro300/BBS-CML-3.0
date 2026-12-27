package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryQuads;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoleAmounts;
import mchorse.bbs_mod.modifiers.geometry.mesh.HolePicture;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Queue;
import java.util.TreeMap;

/**
 * The pictures of the holes of the quads the game writes one by one, whatever they are of, in one texture: so everything that goes into one buffer can have holes. Each quad is found again by where it
 * is at rest. A page is only added to; when it is full, the next draws start another one, and the ones that wait in a queue go on with it. Render thread only.
 */
final class HolePage
{
    /** Texels along a side. A place on it leaves two bits free in each half of the overlay ({@link HoleSourcePatch}). */
    static final int SIDE = 1024;
    private static final int CHANNELS = 4;
    /** The taller a tile is, the more of the page it leaves for the ones with fewer blocks, which are what is left for a draw that needs more than a page: this many times its height, up to a part. */
    private static final int SPARE = 6;
    private static final int MOST_SPARE = SIDE / 5;

    /** How long the draws that wait in a queue can have a page once there is another one. */
    private static final long MOST_WAIT = 2_000_000_000L;
    /** A page that is full before this is not left: what filled it at once would fill the next one too. */
    private static final long LEAST = 250_000_000L;

    private static final Queue<HolePage> LEFT = new ArrayDeque<>();
    private static HolePage current;

    private final HoleTexture texture = new HoleTexture(SIDE, SIDE);
    private final Map<GeometryKey, Map<GeometryQuads.Place, Tile>> tiles = new HashMap<>();
    /** The page before this one, whose pictures do not have to be made again. */
    private HolePage former;
    /** For each height of a tile, where the next one goes: the ones that are as tall share a row. */
    private final int[] ends = new int[SIDE + 1];
    private final int[] tops = new int[SIDE + 1];
    private int bottom = HolePicture.SOLID;
    /** The tiles by where they start: the ones of each row by their left side. */
    private final NavigableMap<Integer, NavigableMap<Integer, Tile>> rows = new TreeMap<>();
    /** The tiles of another page that were asked for here. */
    private final Map<Tile, Tile> taken = new IdentityHashMap<>();
    /** The ones with how many are gone in them. */
    private final Map<BakedTile, Tile> baked = new HashMap<>();
    private final long born = System.nanoTime();
    /** When it stopped being the one of the next draws. */
    private long left;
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

    /** One of the tiles with how many of its blocks are gone. */
    private record BakedTile(Tile tile, HoleAmounts amounts)
    {}

    /** @return the one a batch is going to use until it is drawn */
    static HolePage open()
    {
        if (current == null || current.full)
        {
            HolePage former = current;

            current = new HolePage();
            current.former = former;

            if (former != null)
            {
                former.former = null;
                former.left = System.nanoTime();
                LEFT.add(former);
            }

            /* The memory of the graphics card does not wait for the one of Java, which is what would free them */
            for (HolePage page = LEFT.peek(); page != null && System.nanoTime() - page.left > MOST_WAIT; page = LEFT.peek())
            {
                LEFT.remove().texture.delete();
            }
        }

        return current;
    }

    private HolePage()
    {
        short[] solid = new short[HolePicture.SOLID * HolePicture.SOLID * CHANNELS];

        Arrays.fill(solid, (short) 0xFFFF);
        this.texture.write(0, 0, HolePicture.SOLID, HolePicture.SOLID, solid);
        Arrays.fill(this.ends, SIDE);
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

        if (tile != null)
        {
            return tile;
        }

        Tile former = this.former == null ? null : this.former.find(quads.key(), place);

        tile = this.add(former == null ? quads.picture(GeometryMesh.MAX_PARTS) : former.picture());

        /* The rest of the draw goes on here with bigger blocks */
        for (int most = GeometryMesh.MAX_PARTS / 2; tile == null && most > 0; most /= 2)
        {
            this.full |= System.nanoTime() - this.born > LEAST;
            tile = this.add(quads.picture(most));
        }

        if (tile != null)
        {
            this.tiles.computeIfAbsent(quads.key(), (key) -> new HashMap<>()).put(place, tile);
        }

        return tile;
    }

    /** @return a tile with how many of its blocks are gone in it, or {@code null} when there is no room for it */
    Tile baked(Tile tile, HoleAmounts amounts)
    {
        return this.baked.computeIfAbsent(new BakedTile(tile, amounts), (key) -> this.add(tile.picture().baked(amounts)));
    }

    /** @return the tile a place is on */
    private Tile at(int across, int down)
    {
        Map.Entry<Integer, NavigableMap<Integer, Tile>> row = this.rows.floorEntry(down / HolePicture.PARTS);
        Map.Entry<Integer, Tile> tile = row == null ? null : row.getValue().floorEntry(across / HolePicture.PARTS);

        return tile == null ? null : tile.getValue();
    }

    /**
     * @param from  the page a place is on
     * @param group the bits of the group it is of here
     * @param gone  how many of the blocks are gone, when the picture needs it here, or {@code null}
     * @return the same place of the same picture on this page, or -1 when there is no room for it
     */
    int placeOf(HolePage from, int u, int v, int group, HoleAmounts gone)
    {
        int across = u & Spots.PLACE;
        int down = v & Spots.PLACE;

        if (from != this || gone != null)
        {
            Tile there = from.at(across, down);
            Tile here = there == null || from == this ? there : this.taken.computeIfAbsent(there, (tile) -> this.add(tile.picture()));

            here = here == null || gone == null ? here : this.baked(here, gone);

            if (here == null)
            {
                return -1;
            }

            across += (here.left() - there.left()) * HolePicture.PARTS;
            down += (here.top() - there.top()) * HolePicture.PARTS;
        }

        return (across | down << 16) | group;
    }

    private Tile add(HolePicture picture)
    {
        int across = picture.across(0);
        int down = picture.height();

        if (across >= SIDE || down >= SIDE - HolePicture.SOLID)
        {
            return null;
        }

        if (this.ends[down] + across >= SIDE)
        {
            if (this.bottom + down >= SIDE - Math.min(MOST_SPARE, down * SPARE))
            {
                return null;
            }

            this.ends[down] = 0;
            this.tops[down] = this.bottom;
            this.bottom += down;
        }

        Tile tile = new Tile(picture, this.ends[down], this.tops[down]);
        short[] texels = new short[across * down * CHANNELS];

        for (int row = 0; row < down; row++)
        {
            System.arraycopy(picture.texels(), row * picture.width() * CHANNELS, texels, row * across * CHANNELS, across * CHANNELS);
        }

        this.texture.write(tile.left(), tile.top(), across, down, texels);
        this.ends[down] += across;
        this.rows.computeIfAbsent(tile.top(), (top) -> new TreeMap<>()).put(tile.left(), tile);

        return tile;
    }
}
