package mchorse.bbs_mod.utils.resources;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.IntConsumer;
import java.util.function.IntUnaryOperator;

/** Iterative scanline fill. The writer must change each visited pixel away from the target. */
public final class FloodFill
{
    private FloodFill()
    {}

    public static void fill(int width, int height, int x, int y, IntUnaryOperator read, IntConsumer write)
    {
        if (width <= 0 || height <= 0 || x < 0 || y < 0 || x >= width || y >= height)
        {
            return;
        }

        int target = read.applyAsInt(x + y * width);
        Deque<Integer> pending = new ArrayDeque<>();

        pending.push(x + y * width);

        while (!pending.isEmpty())
        {
            int seed = pending.pop();
            int row = seed / width;
            int left = seed % width;

            if (read.applyAsInt(seed) != target)
            {
                continue;
            }

            while (left > 0 && read.applyAsInt(left - 1 + row * width) == target)
            {
                left--;
            }

            boolean above = false;
            boolean below = false;

            for (int column = left; column < width && read.applyAsInt(column + row * width) == target; column++)
            {
                int index = column + row * width;

                write.accept(index);

                boolean nextAbove = row > 0 && read.applyAsInt(index - width) == target;
                boolean nextBelow = row + 1 < height && read.applyAsInt(index + width) == target;

                if (nextAbove && !above)
                {
                    pending.push(index - width);
                }

                if (nextBelow && !below)
                {
                    pending.push(index + width);
                }

                above = nextAbove;
                below = nextBelow;
            }
        }
    }
}
