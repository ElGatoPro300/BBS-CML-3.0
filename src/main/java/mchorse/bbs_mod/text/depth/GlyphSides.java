package mchorse.bbs_mod.text.depth;

import java.util.ArrayList;
import java.util.List;

/**
 * The edges of a letter, which are its sides when it has thickness: one for each run of pixels with nothing at the other side, holes included. Zero-UI.
 *
 * @param edges in parts of the width and the height of its picture, from 0 to 1
 * @param u     where its picture is the most opaque, in the same parts, and {@code v}: the sides take their color from there
 */
public record GlyphSides(List<Edge> edges, float u, float v)
{
    /** @param x the direction it looks at, away from the letter, and {@code y}, down */
    public record Edge(float x1, float y1, float x2, float y2, int x, int y)
    {}

    /** The pixels of the picture of a letter. */
    public interface Picture
    {
        /** From 0 to 255; it is only asked for the ones inside. */
        int alpha(int x, int y);
    }

    /** @param least the alpha that a pixel needs to be part of the letter */
    public static GlyphSides of(int width, int height, int least, Picture picture)
    {
        boolean[][] solid = new boolean[width + 2][height + 2];
        int most = -1;
        int bestX = 0;
        int bestY = 0;

        for (int y = 0; y < height; y++)
        {
            for (int x = 0; x < width; x++)
            {
                int alpha = picture.alpha(x, y);

                solid[x + 1][y + 1] = alpha >= least;

                if (alpha > most)
                {
                    most = alpha;
                    bestX = x;
                    bestY = y;
                }
            }
        }

        List<Edge> edges = new ArrayList<>();

        for (int y = 0; y <= height; y++)
        {
            addRow(edges, solid, y, width, height, -1);
            addRow(edges, solid, y, width, height, 1);
        }

        for (int x = 0; x <= width; x++)
        {
            addColumn(edges, solid, x, width, height, -1);
            addColumn(edges, solid, x, width, height, 1);
        }

        return new GlyphSides(List.copyOf(edges), (bestX + 0.5F) / width, (bestY + 0.5F) / height);
    }

    /** The edges between a row of pixels and the one above it that look at one way. */
    private static void addRow(List<Edge> edges, boolean[][] solid, int y, int width, int height, int side)
    {
        int start = -1;

        for (int x = 0; x <= width; x++)
        {
            boolean above = x < width && solid[x + 1][y];
            boolean below = x < width && solid[x + 1][y + 1];
            boolean edge = side < 0 ? below && !above : above && !below;

            if (edge && start < 0)
            {
                start = x;
            }
            else if (!edge && start >= 0)
            {
                edges.add(new Edge(start / (float) width, y / (float) height, x / (float) width, y / (float) height, 0, side));
                start = -1;
            }
        }
    }

    private static void addColumn(List<Edge> edges, boolean[][] solid, int x, int width, int height, int side)
    {
        int start = -1;

        for (int y = 0; y <= height; y++)
        {
            boolean left = y < height && solid[x][y + 1];
            boolean right = y < height && solid[x + 1][y + 1];
            boolean edge = side < 0 ? right && !left : left && !right;

            if (edge && start < 0)
            {
                start = y;
            }
            else if (!edge && start >= 0)
            {
                edges.add(new Edge(x / (float) width, start / (float) height, x / (float) width, y / (float) height, side, 0));
                start = -1;
            }
        }
    }
}
