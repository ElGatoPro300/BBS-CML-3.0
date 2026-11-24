package mchorse.bbs_mod.forms.renderers.outline.geometry;

import java.util.List;

/**
 * The silhouette of a text as a grid of cells, in pixels of the font (x to the right, y down), made from the quads the game draws for its glyphs and the texels of the atlas they
 * are cut from. Pure Java (no game types), so it can be checked without a graphics context: the game side only has to give the quads and a way to read the atlas.
 */
public final class OutlineTextGrid
{
    /** The most cells in a grid: a text longer than this has no silhouette and falls back to the copies of the outline. */
    public static final int MAX_CELLS = 4_000_000;

    /** The smallest cell, in pixels of the font: a font of very high resolution is not followed texel by texel. */
    private static final float MIN_CELL = 1F / 8F;

    /**
     * A glyph as the game draws it: four vertices in pixels of the font and their UV in the texture of the atlas (a parallelogram when the text is italic).
     *
     * @param texture the id of the atlas texture the UV are in (what {@link Texels} is asked about)
     */
    public record Quad(float[] x, float[] y, float[] u, float[] v, int texture)
    {}

    /** The texels of the atlases. */
    public interface Texels
    {
        int width(int texture);

        int height(int texture);

        /** @return whether the texel is opaque enough to be part of the glyph */
        boolean opaque(int texture, int x, int y);
    }

    /** The x and y, in pixels of the font, of the corner (the left, top) of the cell {@code (0, 0)}. */
    public final float originX;
    public final float originY;
    /** The side of a cell, in pixels of the font. */
    public final float cell;
    public final int width;
    public final int height;
    private final boolean[] opaque;

    private OutlineTextGrid(float originX, float originY, float cell, int width, int height, boolean[] opaque)
    {
        this.originX = originX;
        this.originY = originY;
        this.cell = cell;
        this.width = width;
        this.height = height;
        this.opaque = opaque;
    }

    /** @return the cells row by row ({@code width * height}), as {@code OutlineMobContour} takes them; shared, not to be changed */
    public boolean[] cells()
    {
        return this.opaque;
    }

    public boolean opaqueAt(int column, int row)
    {
        return column >= 0 && row >= 0 && column < this.width && row < this.height && this.opaque[row * this.width + column];
    }

    /** @return how many cells are part of the text */
    public int count()
    {
        int count = 0;

        for (boolean cell : this.opaque)
        {
            count += cell ? 1 : 0;
        }

        return count;
    }

    /**
     * @return the grid of the quads, or {@code null} when there is no text or it needs more than {@link #MAX_CELLS} cells
     */
    public static OutlineTextGrid build(List<Quad> quads, Texels texels)
    {
        if (quads.isEmpty())
        {
            return null;
        }

        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        float pitch = Float.MAX_VALUE;

        for (Quad quad : quads)
        {
            for (int i = 0; i < 4; i++)
            {
                minX = Math.min(minX, quad.x()[i]);
                minY = Math.min(minY, quad.y()[i]);
                maxX = Math.max(maxX, quad.x()[i]);
                maxY = Math.max(maxY, quad.y()[i]);
            }

            pitch = Math.min(pitch, pitchOf(quad, texels));
        }

        float cell = pitch == Float.MAX_VALUE ? 1F : Math.max(MIN_CELL, pitch);
        float originX = (float) Math.floor(minX / cell) * cell;
        float originY = (float) Math.floor(minY / cell) * cell;
        int width = Math.max(1, (int) Math.ceil((maxX - originX) / cell));
        int height = Math.max(1, (int) Math.ceil((maxY - originY) / cell));

        if ((long) width * height > MAX_CELLS)
        {
            return null;
        }

        boolean[] opaque = new boolean[width * height];

        for (Quad quad : quads)
        {
            int w = texels.width(quad.texture());
            int h = texels.height(quad.texture());

            if (w <= 0 || h <= 0)
            {
                continue;
            }

            triangle(quad, 0, 1, 2, texels, w, h, originX, originY, cell, width, height, opaque);
            triangle(quad, 0, 2, 3, texels, w, h, originX, originY, cell, width, height, opaque);
        }

        return new OutlineTextGrid(originX, originY, cell, width, height, opaque);
    }

    /** @return the pixels of the font one texel of the atlas covers on this quad (its area over the texels its UV span), or the largest value when it cannot be told */
    private static float pitchOf(Quad quad, Texels texels)
    {
        int w = texels.width(quad.texture());
        int h = texels.height(quad.texture());
        float area = Math.abs(shoelace(quad.x(), quad.y()));
        float texelArea = Math.abs(shoelace(quad.u(), quad.v())) * w * h;

        return area <= 0F || texelArea <= 0F ? Float.MAX_VALUE : (float) Math.sqrt(area / texelArea);
    }

    private static float shoelace(float[] a, float[] b)
    {
        float sum = 0F;

        for (int i = 0; i < 4; i++)
        {
            int next = (i + 1) % 4;

            sum += a[i] * b[next] - a[next] * b[i];
        }

        return sum / 2F;
    }

    /** Marks the cells whose center is in the triangle of three vertices of the quad and whose texel, at the UV that point has, is opaque. */
    private static void triangle(Quad quad, int a, int b, int c, Texels texels, int w, int h, float originX, float originY, float cell, int width, int height, boolean[] opaque)
    {
        float ax = quad.x()[a];
        float ay = quad.y()[a];
        float bx = quad.x()[b];
        float by = quad.y()[b];
        float cx = quad.x()[c];
        float cy = quad.y()[c];
        float det = (by - cy) * (ax - cx) + (cx - bx) * (ay - cy);

        if (Math.abs(det) < 1.0E-9F)
        {
            return;
        }

        int first = Math.max(0, (int) Math.floor((Math.min(ax, Math.min(bx, cx)) - originX) / cell));
        int last = Math.min(width - 1, (int) Math.ceil((Math.max(ax, Math.max(bx, cx)) - originX) / cell));
        int top = Math.max(0, (int) Math.floor((Math.min(ay, Math.min(by, cy)) - originY) / cell));
        int bottom = Math.min(height - 1, (int) Math.ceil((Math.max(ay, Math.max(by, cy)) - originY) / cell));

        for (int row = top; row <= bottom; row++)
        {
            float py = originY + (row + 0.5F) * cell;

            for (int column = first; column <= last; column++)
            {
                float px = originX + (column + 0.5F) * cell;
                float l1 = ((by - cy) * (px - cx) + (cx - bx) * (py - cy)) / det;
                float l2 = ((cy - ay) * (px - cx) + (ax - cx) * (py - cy)) / det;
                float l3 = 1F - l1 - l2;

                if (l1 < -1.0E-4F || l2 < -1.0E-4F || l3 < -1.0E-4F)
                {
                    continue;
                }

                float u = l1 * quad.u()[a] + l2 * quad.u()[b] + l3 * quad.u()[c];
                float v = l1 * quad.v()[a] + l2 * quad.v()[b] + l3 * quad.v()[c];
                int tx = Math.max(0, Math.min(w - 1, (int) Math.floor(u * w)));
                int ty = Math.max(0, Math.min(h - 1, (int) Math.floor(v * h)));

                if (texels.opaque(quad.texture(), tx, ty))
                {
                    opaque[row * width + column] = true;
                }
            }
        }
    }
}
