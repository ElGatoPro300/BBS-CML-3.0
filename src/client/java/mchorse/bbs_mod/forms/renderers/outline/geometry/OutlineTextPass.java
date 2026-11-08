package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;

import net.minecraft.client.render.LightmapTextureManager;

import java.util.ArrayList;
import java.util.List;

/**
 * The Outline (Geometry) of a label. The glyphs of a label are quads of an atlas of the game, whose pixels this code cannot reach, so the outline is not a
 * shell: the text itself is drawn again, in the color of the outline, shifted to points around the place of the text, behind it. A glyph shifted to every
 * point of a square of half-size the width covers the glyph grown by that width (a square, as the outlines of the other flat forms are), so the outline
 * follows each letter, its strokes and its holes, and works with whatever the game does to text (a shader pack, the lightmap, the fonts).
 *
 * <p>The points are on the squares of half-size 1, 2... up to the width (and the width itself), about one point for each pixel of the perimeter, so a
 * stroke of one pixel is covered without gaps; the number of points is limited, and a very wide outline on a thin font gets a coarser spacing. The copies
 * go behind the text (the farther the layer is outside, the farther back) and are drawn with a strict depth test, so where copies of the same layer
 * overlap only the first one is drawn and a translucent outline is not darker where they meet. The caller draws the text itself over them. Render
 * thread only.</p>
 */
public final class OutlineTextPass
{
    /** The most copies of the text for all the layers of the form. */
    static final int MAX_COPIES = 96;
    /** How far behind the text the outline is, and how much farther for each layer outside, in pixels of the font. */
    static final float BEHIND = 0.2F;
    static final float LAYER = 0.1F;

    /** Draws the whole text once, shifted. */
    @FunctionalInterface
    public interface Copy
    {
        /**
         * @param dx    pixels of the font to the right
         * @param dy    pixels of the font down
         * @param depth how far behind the text it goes (a translation along Z of the stack of the text)
         * @param argb  the color of the layer, with the opacity
         * @param light the light to draw with (the maximum when the layer is luminous)
         */
        void draw(float dx, float dy, float depth, int argb, int light);
    }

    /** @return the width of the widest layer of the outline of the form, in pixels of the font (0 when it has none) */
    public static float widest(Form form)
    {
        float widest = 0F;

        for (OutlineGeometryLayer layer : OutlineImmediateLayers.layersOf(form, false))
        {
            widest = Math.max(widest, layer.inflate());
        }

        return widest;
    }

    /**
     * @param opacity the opacity of the form
     * @param inert   whether the draw is a picking pass: nothing is drawn
     * @param light   the light of the form
     * @param copy    draws the text once, shifted
     * @param flush   draws what the copies wrote, with a strict depth test (the caller sets it)
     */
    public static void draw(Form form, float opacity, boolean inert, int light, Copy copy, Runnable flush)
    {
        List<OutlineGeometryLayer> layers = OutlineImmediateLayers.layersOf(form, inert);

        if (layers.isEmpty() || opacity <= 0F)
        {
            return;
        }

        /* The copies are shared by the layers: the budget is split, so a form with several layers does not draw the text a hundred times each */
        int budget = Math.max(8, MAX_COPIES / layers.size());
        boolean drawn = false;

        for (int i = 0; i < layers.size(); i++)
        {
            OutlineGeometryLayer layer = layers.get(i);
            float[] color = OutlineGeometryPaint.flat(layer.style(), opacity);

            if (color == null || layer.inflate() <= 0F)
            {
                continue;
            }

            int argb = ((int) (color[3] * 255F + 0.5F) << 24) | ((int) (color[0] * 255F + 0.5F) << 16) | ((int) (color[1] * 255F + 0.5F) << 8) | (int) (color[2] * 255F + 0.5F);
            int lit = layer.style().luminous() ? LightmapTextureManager.MAX_LIGHT_COORDINATE : light;
            float depth = BEHIND + LAYER * (layers.size() - 1 - i);

            for (float[] point : points(layer.inflate(), budget))
            {
                copy.draw(point[0], point[1], depth, argb, lit);
                drawn = true;
            }
        }

        if (drawn)
        {
            flush.run();
        }
    }

    /**
     * The shifts that cover a glyph grown by the width: points on the squares of half-size 1, 2... up to the width, spaced a pixel apart along the
     * perimeter (more apart when the budget is short), always with the corners and the middles of the sides.
     */
    static List<float[]> points(float width, int budget)
    {
        int rings = Math.max(1, (int) Math.ceil(width));
        float spacing = 1F;

        /* A square of half-size r has a perimeter of 8r: one point for each pixel of it, in all the rings, within the budget */
        while (count(width, rings, spacing) > budget && spacing < 8F)
        {
            spacing *= 2F;
        }

        List<float[]> points = new ArrayList<>();

        for (int ring = 1; ring <= rings; ring++)
        {
            float r = width * ring / rings;
            int n = pointsOf(r, spacing);

            for (int j = 0; j < n; j++)
            {
                points.add(onSquare(r, 8F * r * j / n));
            }
        }

        return points;
    }

    private static int count(float width, int rings, float spacing)
    {
        int total = 0;

        for (int ring = 1; ring <= rings; ring++)
        {
            total += pointsOf(width * ring / rings, spacing);
        }

        return total;
    }

    /** A multiple of 8, so the corners and the middles of the sides are among the points. */
    private static int pointsOf(float r, float spacing)
    {
        return Math.max(8, (int) Math.ceil(8F * r / spacing / 8F) * 8);
    }

    /** The point at {@code s} along the perimeter of the square of half-size r, from the corner (-r, -r) around. */
    private static float[] onSquare(float r, float s)
    {
        float side = 2F * r;

        if (s < side)
        {
            return new float[] {-r + s, -r};
        }

        if (s < 2F * side)
        {
            return new float[] {r, -r + (s - side)};
        }

        if (s < 3F * side)
        {
            return new float[] {r - (s - 2F * side), r};
        }

        return new float[] {-r, r - (s - 3F * side)};
    }
}
