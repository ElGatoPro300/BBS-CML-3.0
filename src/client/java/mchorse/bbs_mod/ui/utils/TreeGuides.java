package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;

/**
 * Utility for calculating hierarchical tree guide lines bitmasks and rendering visual tree branches.
 */
public final class TreeGuides
{
    public static final int DEFAULT_INDENT = 8;
    public static final int DEFAULT_PADDING = 4;
    public static final int DEFAULT_COLOR = 0x33ffffff;

    public record Meta(int depth, int lines, boolean last)
    {
        public static final Meta ROOT = new Meta(0, 0, false);
    }

    private TreeGuides()
    {}

    public static int childLines(int lines, int depth, boolean last)
    {
        return !last && depth > 0 ? lines | (1 << (depth - 1)) : lines;
    }

    public static int guideX(int x, int level)
    {
        return guideX(x, level, DEFAULT_PADDING, DEFAULT_INDENT);
    }

    public static int guideX(int x, int level, int padding, int indent)
    {
        return x + padding + level * indent + 2;
    }

    public static void render(Batcher2D batcher, int x, int y, int h, Meta meta, int textX)
    {
        if (meta != null && meta.depth > 0)
        {
            render(batcher, x, y, h, meta.depth, meta.lines, meta.last, textX, DEFAULT_PADDING, DEFAULT_INDENT, DEFAULT_COLOR);
        }
    }

    public static void render(
        Batcher2D batcher,
        int x,
        int y,
        int h,
        int depth,
        int lines,
        boolean last,
        int textX
    )
    {
        render(batcher, x, y, h, depth, lines, last, textX, DEFAULT_PADDING, DEFAULT_INDENT, DEFAULT_COLOR);
    }

    public static void render(
        Batcher2D batcher,
        int x,
        int y,
        int h,
        int depth,
        int lines,
        boolean last,
        int textX,
        int padding,
        int indent,
        int color
    )
    {
        if (depth <= 0)
        {
            return;
        }

        int mid = y + h / 2;

        for (int level = 0; level < depth - 1; level++)
        {
            if ((lines & (1 << level)) != 0)
            {
                int lx = guideX(x, level, padding, indent);
                batcher.box(lx, y, lx + 1, y + h, color);
            }
        }

        int lx = guideX(x, depth - 1, padding, indent);
        batcher.box(lx, y, lx + 1, last ? mid + 1 : y + h, color);
        batcher.box(lx + 1, mid, textX - 2, mid + 1, color);
    }
}
