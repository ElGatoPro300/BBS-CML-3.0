package mchorse.bbs_mod.modifiers.outlinepercube;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntSupplier;

/**
 * The marks of the boxes of a form that is drawn in several parts and passes. A box that was drawn before has the mark it had, and so does a layer of it (the
 * same box, a little larger or smaller: the wool of a sheep, the sleeves of a player), unless the layers have a mark of their own. Zero-UI.
 */
public final class CubeBoxes
{
    /** How far apart, in blocks and by the size of the box, the centers of the same box can be, and the side of the cells they are looked for in. */
    private static final float NEAR = 0.005F;
    private static final float NEAR_SIZE = 0.02F;
    private static final float CELL = 0.25F;
    /** How much the growth of a layer can change from one side to another, by {@link #near}, and how much it can be by the smallest half side of the inner box. */
    private static final float UNEVEN = 4F;
    private static final float GROWTH = 1.1F;

    private record Marked(QuadCubes.Box box, int mark)
    {}

    private final Map<Long, List<Marked>> cells = new HashMap<>();

    /**
     * @param layers whether a layer has a mark of its own
     * @param next   gives a new mark
     */
    public int mark(QuadCubes.Box box, boolean layers, IntSupplier next)
    {
        Marked layer = null;

        for (int x = cell(box.center.x - NEAR); x <= cell(box.center.x + NEAR); x++)
        {
            for (int y = cell(box.center.y - NEAR); y <= cell(box.center.y + NEAR); y++)
            {
                for (int z = cell(box.center.z - NEAR); z <= cell(box.center.z + NEAR); z++)
                {
                    for (Marked other : this.cells.getOrDefault(key(x, y, z), List.of()))
                    {
                        float growth = growth(box, other.box);

                        if (Math.abs(growth) <= near(other.box))
                        {
                            return other.mark;
                        }

                        layer = !layers && layer == null && !Float.isNaN(growth) ? other : layer;
                    }
                }
            }
        }

        Marked marked = new Marked(box, layer == null ? next.getAsInt() : layer.mark);

        this.cells.computeIfAbsent(key(cell(box.center.x), cell(box.center.y), cell(box.center.z)), (key) -> new ArrayList<>(1)).add(marked);

        return marked.mark;
    }

    private static int cell(float value)
    {
        return (int) Math.floor(value / CELL);
    }

    private static long key(int x, int y, int z)
    {
        return (x & 0x1FFFFFL) << 42 | (y & 0x1FFFFFL) << 21 | z & 0x1FFFFFL;
    }

    /** @return how much two measures of a box can differ and be the same */
    private static float near(QuadCubes.Box box)
    {
        return Math.min(NEAR, NEAR_SIZE * (box.sides[0].length() + box.sides[1].length() + box.sides[2].length()) / 3F);
    }

    /** @return how much larger than the other a box is on every side, or NaN when it is not the same box grown evenly */
    private static float growth(QuadCubes.Box box, QuadCubes.Box other)
    {
        float near = near(other);

        if (box.center.distance(other.center) > near)
        {
            return Float.NaN;
        }

        float least = Float.MAX_VALUE;
        float most = -Float.MAX_VALUE;
        float smallest = Float.MAX_VALUE;

        for (Vector3f side : box.sides)
        {
            float length = side.length();
            float match = otherSide(side, length, other);

            if (Float.isNaN(match))
            {
                return Float.NaN;
            }

            least = Math.min(least, length - match);
            most = Math.max(most, length - match);
            smallest = Math.min(smallest, Math.min(length, match));
        }

        float growth = (least + most) / 2F;

        return most - least > UNEVEN * near || Math.abs(growth) > Math.max(smallest * GROWTH, near) ? Float.NaN : growth;
    }

    /** @return the length of the side of a box along one of another: a side with no length (of a plane) is along what the other two are not */
    private static float otherSide(Vector3f side, float length, QuadCubes.Box other)
    {
        float flat = Float.NaN;

        for (Vector3f candidate : other.sides)
        {
            float size = candidate.length();

            if (size < 1.0E-5F || length < 1.0E-5F)
            {
                flat = Float.isNaN(flat) ? size : Math.min(flat, size);
            }
            else if (Math.abs(side.dot(candidate)) > 0.9999F * length * size)
            {
                return size;
            }
        }

        return flat;
    }
}
