package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.rendering.soft.SoftRange;

import net.minecraft.core.BlockPos;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The vertices of one block cell inside one layer, used to draw a soft
 * structure back to front: the sort unit is the block, not the face.
 *
 * @param layer       index of the layer in the structure
 * @param first       first vertex in the layer buffer
 * @param count       vertex count
 * @param translucent whether the layer is a translucent one (glass, ...), which does not stamp depth
 * @param x           block center, structure space
 */
record BlockGroup(int layer, int first, int count, boolean translucent, float x, float y, float z)
{
    /**
     * Splits a layer buffer into the runs of quads that belong to one block cell.
     * A quad belongs to the cell its center is in, nudged against its normal so a
     * face on the cell boundary stays in its own block. Layers that are not made
     * of quads become one group around their center.
     */
    static List<BlockGroup> split(int layerIndex, ByteBuffer buf, int count, PrimitiveTopology mode, boolean translucent)
    {
        List<BlockGroup> out = new ArrayList<>();

        if (mode != PrimitiveTopology.QUADS)
        {
            float x = 0F;
            float y = 0F;
            float z = 0F;

            for (int i = 0; i < count; i++)
            {
                x += buf.getFloat(i * BakedBuffer.STRIDE);
                y += buf.getFloat(i * BakedBuffer.STRIDE + 4);
                z += buf.getFloat(i * BakedBuffer.STRIDE + 8);
            }

            out.add(new BlockGroup(layerIndex, 0, count, translucent, x / count, y / count, z / count));

            return out;
        }

        int firstOfGroup = 0;
        long currentCell = Long.MIN_VALUE;
        float cx = 0F;
        float cy = 0F;
        float cz = 0F;

        for (int quad = 0; quad < count / 4; quad++)
        {
            int base = quad * 4 * BakedBuffer.STRIDE;
            float x = 0F;
            float y = 0F;
            float z = 0F;

            for (int v = 0; v < 4; v++)
            {
                x += buf.getFloat(base + v * BakedBuffer.STRIDE) / 4F;
                y += buf.getFloat(base + v * BakedBuffer.STRIDE + 4) / 4F;
                z += buf.getFloat(base + v * BakedBuffer.STRIDE + 8) / 4F;
            }

            x -= buf.get(base + 28) / 127F * 0.01F;
            y -= buf.get(base + 29) / 127F * 0.01F;
            z -= buf.get(base + 30) / 127F * 0.01F;

            int bx = (int) Math.floor(x);
            int by = (int) Math.floor(y);
            int bz = (int) Math.floor(z);
            long cell = BlockPos.asLong(bx, by, bz);

            if (cell != currentCell)
            {
                if (currentCell != Long.MIN_VALUE)
                {
                    out.add(new BlockGroup(layerIndex, firstOfGroup, quad * 4 - firstOfGroup, translucent, cx, cy, cz));
                }

                firstOfGroup = quad * 4;
                currentCell = cell;
                cx = bx + 0.5F;
                cy = by + 0.5F;
                cz = bz + 0.5F;
            }
        }

        if (currentCell != Long.MIN_VALUE)
        {
            out.add(new BlockGroup(layerIndex, firstOfGroup, count - firstOfGroup, translucent, cx, cy, cz));
        }

        return out;
    }

    /** Orders some blocks from the farthest to the nearest. Those at the same distance stay as they are, layer after layer, so solids come before cutouts and glass. */
    static List<BlockGroup> backToFront(List<BlockGroup> groups, Matrix4f eye, SoftRange range)
    {
        long[] keys = new long[groups.size()];
        int count = 0;
        Vector3f point = new Vector3f();

        /* The distance once for each block, and not in every comparison: the bits of a positive number are in the order of the numbers */
        for (int i = 0; i < keys.length; i++)
        {
            BlockGroup group = groups.get(i);
            float distance = eye.transformPosition(point.set(group.x(), group.y(), group.z())).lengthSquared();

            if (range.contains(distance))
            {
                keys[count] = (long) (Integer.MAX_VALUE - Float.floatToIntBits(distance)) << 32 | i;
                count += 1;
            }
        }

        Arrays.sort(keys, 0, count);

        List<BlockGroup> ordered = new ArrayList<>(count);

        for (int i = 0; i < count; i++)
        {
            ordered.add(groups.get((int) keys[i]));
        }

        return ordered;
    }
}
