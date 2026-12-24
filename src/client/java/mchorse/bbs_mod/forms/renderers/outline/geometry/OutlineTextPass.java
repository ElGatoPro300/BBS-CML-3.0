package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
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
         * @param depth how far behind the text the layer is: not a shift of the copy (that is only behind from the front) but the offset of depth the draw
         *              of the layer is given (see {@link Flush})
         * @param argb  the color of the layer, with the opacity
         * @param light the light to draw with (the maximum when the layer is luminous)
         */
        void draw(float dx, float dy, float depth, int argb, int light);
    }

    /** Draws a layer from the exact silhouette of the text instead of copies of it. */
    @FunctionalInterface
    public interface Geometry
    {
        /**
         * @param index the place of the layer among {@code count}, 0 the outermost
         * @return whether the layer was drawn (otherwise its copies are)
         */
        boolean draw(OutlineGeometryLayer layer, int index, int count);
    }

    /** Draws what the copies of a layer wrote, with the emission the pack gives it (0 for none) and how far back the layer is (see {@link Copy}). */
    @FunctionalInterface
    public interface Flush
    {
        void run(float emission, float depth);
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
     * @param flush   draws what the copies of a layer wrote, with a strict depth test (the caller sets it)
     * The glow of a layer is baked into its own draw (the caller turns the emission it is given into the emission of a pack or into the color of the
     * program), and not made by a redraw of its copies, which overlap and would add their light, or darken, more than once.
     * @param formPlan the color plan of the form, whose glow that reaches the whole form is added to the glow of every layer
     */
    /** @param geometry draws the layers it can from the silhouette of the text, or {@code null} for copies only */
    public static void draw(Form form, ColorPassPlan formPlan, float opacity, boolean inert, int light, Copy copy, Flush flush, Geometry geometry)
    {
        List<OutlineGeometryLayer> layers = OutlineFlatPass.withFormGlow(OutlineImmediateLayers.layersOf(form, inert), formPlan);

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

            boolean[] made = {false};
            int index = i;

            if (geometry != null)
            {
                OutlineGeometryPaint.layer(layer.style(), () -> made[0] = geometry.draw(layer, index, layers.size()));
            }

            if (made[0])
            {
                continue;
            }

            float emission = Math.max(0F, layer.style().glow());
            int tint = layer.style().glowTint();
            /* A darkening glow, which no emission makes, darkens the layer itself: its color is dimmed by the intensity */
            float dim = layer.style().glow() < 0F ? Math.max(0F, 1F + layer.style().glow()) : 1F;
            float tr = (emission > 0F ? (tint >> 16 & 255) / 255F : 1F) * dim;
            float tg = (emission > 0F ? (tint >> 8 & 255) / 255F : 1F) * dim;
            float tb = (emission > 0F ? (tint & 255) / 255F : 1F) * dim;
            int argb = ((int) (color[3] * 255F + 0.5F) << 24) | ((int) (color[0] * tr * 255F + 0.5F) << 16) | ((int) (color[1] * tg * 255F + 0.5F) << 8) | (int) (color[2] * tb * 255F + 0.5F);
            int lit = layer.style().luminous() ? LightmapTextureManager.MAX_LIGHT_COORDINATE : light;

            float depth = BEHIND + LAYER * (layers.size() - 1 - i);

            for (float[] point : points(layer.inflate(), budget))
            {
                copy.draw(point[0], point[1], depth, argb, lit);
                drawn = true;
            }

            /* One draw for each layer: its emission is its own, and the layers outside are farther back, so the strict test still sorts them */
            if (drawn)
            {
                /* The boost follows the opacity of the layer, as the other families' (OutlineGeometryRenderer#emissionOf): the pack adds it to the light of the pixel, which blends with the alpha but
                 * saturates, so a faint outline with the full boost looked almost opaque, and more so than the one drawn after the frame, which has none (the step of the label at about 0.17) */
                flush.run(emission * Math.max(0F, Math.min(1F, opacity)), depth);
                drawn = false;
            }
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
