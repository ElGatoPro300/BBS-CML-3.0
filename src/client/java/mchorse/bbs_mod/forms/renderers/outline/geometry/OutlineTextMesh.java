package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;

import net.minecraft.util.ARGB;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.Arrays;
import java.util.List;

/** The glyphs of a text as triangles where they are drawn: also where the geometry modifiers leave them, as the text itself. */
final class OutlineTextMesh
{
    private static final int[] ORDER = {0, 1, 2, 0, 2, 3};

    /** Three for each vertex. */
    final float[] positions;
    final float[] normals;
    /** Two for each vertex. */
    final float[] uvs;
    final int count;

    /** Keeps the corners of the quads that are written to it. */
    private static final class Corners implements VertexConsumer
    {
        /** The place, the normal and the texture of each one. */
        private static final int SIZE = 8;

        private float[] values = new float[SIZE * 64];
        private int count;

        private void put(int offset, float a, float b)
        {
            this.values[(this.count - 1) * SIZE + offset] = a;
            this.values[(this.count - 1) * SIZE + offset + 1] = b;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z)
        {
            this.count += 1;

            if (this.count * SIZE > this.values.length)
            {
                this.values = Arrays.copyOf(this.values, this.values.length * 2);
            }

            this.put(0, x, y);
            this.put(2, z, 0F);

            return this;
        }

        @Override
        public VertexConsumer setColor(int color)
        {
            return this.setColor(ARGB.red(color), ARGB.green(color), ARGB.blue(color), ARGB.alpha(color));
        }

        @Override
        public VertexConsumer setLineWidth(float width)
        {
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha)
        {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v)
        {
            this.put(6, u, v);

            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v)
        {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v)
        {
            return this;
        }

        @Override
        public VertexConsumer setUv3(float u, float v)
        {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z)
        {
            this.put(3, x, y);
            this.values[(this.count - 1) * SIZE + 5] = z;

            return this;
        }
    }

    /**
     * @param quads  the glyph quads of the text, in pixels of the font
     * @param matrix the one that takes pixels of the font to the space of the draw (the stack of the text)
     */
    static OutlineTextMesh of(List<OutlineTextGrid.Quad> quads, Matrix4f matrix)
    {
        GeometryStream stream = FormUtilsClient.getProvider().getStream();
        Corners corners = new Corners();
        VertexConsumer consumer = stream == null ? corners : stream.wrap(corners);
        Vector3f normal = matrix.transformDirection(new Vector3f(0F, 0F, 1F)).normalize();
        Vector3f position = new Vector3f();

        for (OutlineTextGrid.Quad quad : quads)
        {
            for (int corner = 0; corner < 4; corner++)
            {
                matrix.transformPosition(position.set(quad.x()[corner], quad.y()[corner], 0F));
                consumer.addVertex(position.x, position.y, position.z);
                consumer.setUv(quad.u()[corner], quad.v()[corner]);
                consumer.setNormal(normal.x, normal.y, normal.z);
            }
        }

        return new OutlineTextMesh(corners);
    }

    private OutlineTextMesh(Corners corners)
    {
        this.count = corners.count / 4 * ORDER.length;
        this.positions = new float[this.count * 3];
        this.normals = new float[this.count * 3];
        this.uvs = new float[this.count * 2];

        for (int i = 0; i < this.count; i++)
        {
            int from = (i / ORDER.length * 4 + ORDER[i % ORDER.length]) * Corners.SIZE;

            System.arraycopy(corners.values, from, this.positions, i * 3, 3);
            System.arraycopy(corners.values, from + 3, this.normals, i * 3, 3);
            System.arraycopy(corners.values, from + 6, this.uvs, i * 2, 2);
        }
    }
}
