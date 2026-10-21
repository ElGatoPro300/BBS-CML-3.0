package mchorse.bbs_mod.forms.renderers.mob;

import net.minecraft.client.render.VertexConsumer;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Sorts the faces of a translucent mob back to front. A vanilla mob writes the quads of its model parts into the
 * buffer of its render layer in the order of the model, which is not the order of the distance to the camera; with
 * blending and no depth writes, a face behind another can end up drawn over it (the underside of a body over its top).
 * While one is active, the model parts of the draw write into a recorder instead; {@link #flush()} then writes every
 * quad into the real buffer, farthest first, by the distance of its center in eye space. No culling is needed: the
 * faces that point away are just the farthest ones. The quads that are not model parts (held items, the elytra) are
 * written as usual, and only the quads of one buffer are sorted among themselves.
 */
public final class MobQuadSorter implements AutoCloseable
{
    private static final ThreadLocal<MobQuadSorter> ACTIVE = new ThreadLocal<>();

    private final Map<VertexConsumer, Recorder> recorders = new IdentityHashMap<>();
    private final List<VertexConsumer> order = new ArrayList<>();

    private MobQuadSorter()
    {}

    /** Starts sorting the model parts drawn on this thread until {@link #close()}. */
    public static MobQuadSorter begin()
    {
        MobQuadSorter sorter = new MobQuadSorter();

        ACTIVE.set(sorter);

        return sorter;
    }

    /** @return what a model part should write its quads into: a recorder while a sorter is active, otherwise {@code real} */
    public static VertexConsumer intercept(VertexConsumer real)
    {
        MobQuadSorter sorter = ACTIVE.get();

        if (sorter == null)
        {
            return real;
        }

        Recorder recorder = sorter.recorders.get(real);

        if (recorder == null)
        {
            recorder = new Recorder();
            sorter.recorders.put(real, recorder);
            sorter.order.add(real);
        }

        return recorder;
    }

    /** Writes what the active sorter has recorded, if there is one. */
    public static void flushActive()
    {
        MobQuadSorter sorter = ACTIVE.get();

        if (sorter != null)
        {
            sorter.flush();
        }
    }

    /**
     * Writes the recorded quads into their buffers, farthest first. The buffers must still be open: the provider
     * closes the one of a layer when another layer is asked for, so it flushes before that.
     */
    public void flush()
    {
        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix());

        for (VertexConsumer real : this.order)
        {
            this.recorders.get(real).replay(real, modelView);
        }

        this.recorders.clear();
        this.order.clear();
    }

    @Override
    public void close()
    {
        ACTIVE.remove();
    }

    /** The vertices a model part wrote, in order; four to a quad. */
    private static final class Recorder implements VertexConsumer
    {
        private static final int FLOATS = 8;
        private static final int INTS = 8;

        private float[] floats = new float[FLOATS * 256];
        private int[] ints = new int[INTS * 256];
        private int count = -1;

        @Override
        public VertexConsumer vertex(float x, float y, float z)
        {
            this.count += 1;

            if ((this.count + 1) * FLOATS > this.floats.length)
            {
                this.floats = Arrays.copyOf(this.floats, this.floats.length * 2);
                this.ints = Arrays.copyOf(this.ints, this.ints.length * 2);
            }

            int f = this.count * FLOATS;

            this.floats[f] = x;
            this.floats[f + 1] = y;
            this.floats[f + 2] = z;

            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha)
        {
            int i = this.count * INTS;

            this.ints[i] = red;
            this.ints[i + 1] = green;
            this.ints[i + 2] = blue;
            this.ints[i + 3] = alpha;

            return this;
        }

        @Override
        public VertexConsumer texture(float u, float v)
        {
            this.floats[this.count * FLOATS + 3] = u;
            this.floats[this.count * FLOATS + 4] = v;

            return this;
        }

        @Override
        public VertexConsumer overlay(int u, int v)
        {
            this.ints[this.count * INTS + 4] = u;
            this.ints[this.count * INTS + 5] = v;

            return this;
        }

        @Override
        public VertexConsumer light(int u, int v)
        {
            this.ints[this.count * INTS + 6] = u;
            this.ints[this.count * INTS + 7] = v;

            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z)
        {
            int f = this.count * FLOATS;

            this.floats[f + 5] = x;
            this.floats[f + 6] = y;
            this.floats[f + 7] = z;

            return this;
        }

        private void replay(VertexConsumer target, Matrix4f modelView)
        {
            int vertices = this.count + 1;
            int quads = vertices / 4;
            double[] distances = new double[quads];
            Integer[] sorted = new Integer[quads];
            Vector3f center = new Vector3f();

            for (int quad = 0; quad < quads; quad++)
            {
                float x = 0F;
                float y = 0F;
                float z = 0F;

                for (int corner = 0; corner < 4; corner++)
                {
                    int f = (quad * 4 + corner) * FLOATS;

                    x += this.floats[f];
                    y += this.floats[f + 1];
                    z += this.floats[f + 2];
                }

                modelView.transformPosition(x / 4F, y / 4F, z / 4F, center);

                distances[quad] = (double) center.x * center.x + (double) center.y * center.y + (double) center.z * center.z;
                sorted[quad] = quad;
            }

            /* Farthest first; quads at the same distance keep the order the model wrote them in */
            Arrays.sort(sorted, (a, b) ->
            {
                int compare = Double.compare(distances[b], distances[a]);

                return compare != 0 ? compare : Integer.compare(a, b);
            });

            for (int quad : sorted)
            {
                for (int corner = 0; corner < 4; corner++)
                {
                    this.write(target, quad * 4 + corner);
                }
            }

            for (int vertex = quads * 4; vertex < vertices; vertex++)
            {
                this.write(target, vertex);
            }
        }

        /** Statement style: some consumers return their delegate from the setters. */
        private void write(VertexConsumer target, int vertex)
        {
            int f = vertex * FLOATS;
            int i = vertex * INTS;

            target.vertex(this.floats[f], this.floats[f + 1], this.floats[f + 2]);
            target.color(this.ints[i], this.ints[i + 1], this.ints[i + 2], this.ints[i + 3]);
            target.texture(this.floats[f + 3], this.floats[f + 4]);
            target.overlay(this.ints[i + 4], this.ints[i + 5]);
            target.light(this.ints[i + 6], this.ints[i + 7]);
            target.normal(this.floats[f + 5], this.floats[f + 6], this.floats[f + 7]);
        }
    }
}
