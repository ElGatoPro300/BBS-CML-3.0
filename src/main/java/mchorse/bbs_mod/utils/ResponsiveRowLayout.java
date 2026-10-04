package mchorse.bbs_mod.utils;

/** Measures wrapped control rows without depending on widgets or the game engine. */
public final class ResponsiveRowLayout
{
    private ResponsiveRowLayout()
    {}

    /** Zero widths denote flexible controls; each returned cell contains x, y, width and height. */
    public static int[][] measure(int available, int gap, int minimum, int[] widths, int[] heights)
    {
        available = Math.max(1, available);
        int[][] cells = new int[widths.length][4];
        int start = 0;
        int y = 0;

        while (start < widths.length)
        {
            int end = start;
            int used = 0;
            int flexible = 0;
            int height = 0;

            while (end < widths.length)
            {
                int width = Math.min(available, widths[end] > 0 ? widths[end] : minimum);
                int next = used + (end == start ? 0 : gap) + width;

                if (end > start && next > available)
                {
                    break;
                }

                used = next;
                flexible += widths[end] <= 0 ? 1 : 0;
                height = Math.max(height, heights[end]);
                end ++;
            }

            int spare = Math.max(0, available - used);
            int x = 0;

            for (int i = start; i < end; i++)
            {
                int width = Math.min(available, widths[i] > 0 ? widths[i] : minimum);

                if (widths[i] <= 0 && flexible > 0)
                {
                    int extra = spare / flexible;

                    width += extra;
                    spare -= extra;
                    flexible --;
                }

                cells[i] = new int[] {x, y, width, heights[i]};
                x += width + gap;
            }

            y += height + gap;
            start = end;
        }

        return cells;
    }
}
