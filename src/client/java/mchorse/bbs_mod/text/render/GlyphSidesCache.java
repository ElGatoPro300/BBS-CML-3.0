package mchorse.bbs_mod.text.render;

import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextQuads;
import mchorse.bbs_mod.text.depth.GlyphSides;

import net.minecraft.client.renderer.rendertype.RenderType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The sides of the letters of every font. Their pictures are read from the texture they are in, once for each letter. */
public final class GlyphSidesCache
{
    /** What the program of the text leaves out of a letter is under this. */
    private static final int LEAST_ALPHA = 26;
    private static final int KEPT = 4096;
    private static final GlyphSides NONE = new GlyphSides(List.of(), 0F, 0F);

    private final Map<Key, GlyphSides> sides = new HashMap<>();

    /** Where the picture of a letter is. */
    private record Key(RenderType layer, float u1, float v1, float u2, float v2)
    {}

    public GlyphSides get(RenderType layer, float u1, float v1, float u2, float v2, OutlineTextQuads.Atlases atlases)
    {
        Key key = new Key(layer, u1, v1, u2, v2);
        GlyphSides sides = this.sides.get(key);

        if (sides == null)
        {
            if (this.sides.size() >= KEPT)
            {
                this.sides.clear();
            }

            sides = read(key, OutlineTextQuads.textureOf(layer), atlases);
            this.sides.put(key, sides);
        }

        return sides;
    }

    private static GlyphSides read(Key key, int texture, OutlineTextQuads.Atlases atlases)
    {
        /* The corners are a bit inside of the pixels at the edges */
        int x = (int) Math.floor(key.u1() * atlases.width(texture));
        int y = (int) Math.floor(key.v1() * atlases.height(texture));
        int width = (int) Math.ceil(key.u2() * atlases.width(texture)) - x;
        int height = (int) Math.ceil(key.v2() * atlases.height(texture)) - y;

        return width <= 0 || height <= 0 ? NONE : GlyphSides.of(width, height, LEAST_ALPHA, (column, row) -> atlases.alpha(texture, x + column, y + row));
    }

    /** The fonts were loaded again, so their letters are somewhere else. */
    public void clear()
    {
        this.sides.clear();
    }
}
