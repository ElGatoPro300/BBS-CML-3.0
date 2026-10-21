package mchorse.bbs_mod.utils.pose;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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

    private BoneTextureRanges()
    {}
}
