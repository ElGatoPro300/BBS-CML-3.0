package mchorse.bbs_mod.utils.pose;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntUnaryOperator;

/** Assigns complete triangles to their dominant joint without changing skin weights or draw order. */
public final class BoneTextureRanges
{
    public record Range(int first, int count, int bone) {}

    public static List<Range> compile(int[] bones, float[] weights)
    {
        List<Range> ranges = new ArrayList<>();
        int count = bones.length / 4;
        for (int vertex = 0; vertex + 2 < count; vertex += 3)
        {
            Map<Integer, Float> totals = new HashMap<>();
            int dominant = 0;
            float maximum = 0F;
            for (int slot = vertex * 4; slot < (vertex + 3) * 4; slot++)
            {
                if (weights[slot] <= 0F) continue;
                float total = totals.merge(bones[slot], weights[slot], Float::sum);
                if (total > maximum)
                {
                    maximum = total;
                    dominant = bones[slot];
                }
            }
            if (!ranges.isEmpty() && ranges.get(ranges.size() - 1).bone() == dominant)
            {
                Range previous = ranges.remove(ranges.size() - 1);
                ranges.add(new Range(previous.first(), previous.count() + 3, dominant));
            }
            else ranges.add(new Range(vertex, 3, dominant));
        }

        return List.copyOf(ranges);
    }

    /**
     * The same ranges once the triangles are cut into more of them.
     *
     * @param first the first triangle made of each one there was, and of the one after the last
     */
    public static List<Range> cut(List<Range> ranges, IntUnaryOperator first)
    {
        List<Range> cut = new ArrayList<>();

        for (Range range : ranges)
        {
            int start = first.applyAsInt(range.first() / 3) * 3;
            int end = first.applyAsInt((range.first() + range.count()) / 3) * 3;

            /* The second triangle of a face is drawn with the first, which may be of another range of the bone */
            if (end > start)
            {
                cut.add(new Range(start, end - start, range.bone()));
            }
        }

        return List.copyOf(cut);
    }

    private BoneTextureRanges()
    {}
}
