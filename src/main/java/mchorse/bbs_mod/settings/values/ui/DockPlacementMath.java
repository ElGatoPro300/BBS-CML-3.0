package mchorse.bbs_mod.settings.values.ui;

/** Engine-independent geometry for dock placement and window resizing. */
public final class DockPlacementMath
{
    public static final int LEFT = 1;
    public static final int RIGHT = 2;
    public static final int TOP = 4;
    public static final int BOTTOM = 8;

    /** Corners choose the closest eligible edge in pixels, rather than axis priority. */
    public static int dropEdge(int width, int height, int x, int y, float margin)
    {
        int edge = -1;
        int nearest = Integer.MAX_VALUE;
        int[] distances = {x, width - x, y, height - y};
        for (int i = 0; i < distances.length; i++)
        {
            int span = i < 2 ? width : height;
            if (span > 0 && distances[i] < span * margin && distances[i] < nearest)
            {
                nearest = distances[i];
                edge = i;
            }
        }
        return edge;
    }

    /** Snap only within six pixels, so the rest of the drag remains continuous. */
    public static float snapRatio(float ratio, float extent)
    {
        float result = ratio;
        float nearest = 6F;
        for (float candidate : new float[] {0.25F, 1F / 3F, 0.5F, 2F / 3F, 0.75F})
        {
            float distance = Math.abs(candidate - ratio) * extent;
            if (distance <= nearest)
            {
                result = candidate;
                nearest = distance;
            }
        }
        return result;
    }

    public static float dragRatio(float ratio, float delta, float extent, boolean fine)
    {
        if (extent <= 0F)
        {
            return ratio;
        }
        return Math.max(EditorLayoutNode.MIN_RATIO, Math.min(EditorLayoutNode.MAX_RATIO,
            ratio + delta / extent * (fine ? 0.1F : 1F)));
    }

    /** Resize against the original rectangle while keeping opposite edges stationary. */
    public static int[] resize(int x, int y, int width, int height, int edges, int dx, int dy,
        int availableWidth, int availableHeight, int minWidth, int minHeight)
    {
        int right = x + width;
        int bottom = y + height;
        if ((edges & LEFT) != 0)
        {
            x = Math.max(0, Math.min(right - Math.min(minWidth, width), x + dx));
        }
        if ((edges & RIGHT) != 0)
        {
            right = Math.min(availableWidth, Math.max(x + Math.min(minWidth, availableWidth - x), right + dx));
        }
        if ((edges & TOP) != 0)
        {
            y = Math.max(0, Math.min(bottom - Math.min(minHeight, height), y + dy));
        }
        if ((edges & BOTTOM) != 0)
        {
            bottom = Math.min(availableHeight, Math.max(y + Math.min(minHeight, availableHeight - y), bottom + dy));
        }
        return new int[] {x, y, right - x, bottom - y};
    }

    private DockPlacementMath()
    {}

    /** Keeps unsnapped progress so modifier changes do not accumulate rounding errors. */
    public static final class SplitterDrag
    {
        private float ratio;
        private float input;

        public void begin(float ratio, float input)
        {
            this.ratio = ratio;
            this.input = input;
        }

        public float update(float input, float extent, boolean fine, boolean snap)
        {
            this.ratio = dragRatio(this.ratio, input - this.input, extent, fine);
            this.input = input;
            return snap ? snapRatio(this.ratio, extent) : this.ratio;
        }
    }
}
