package mchorse.bbs_mod.forms.renderers.mob;

import net.minecraft.client.render.VertexConsumer;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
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
 *
 * <p>It runs for every translucent mob of every frame, so it does not allocate once warm: one sorter per thread is
 * reused, its recorders (and their arrays) are pooled and keep their capacity, and the quads are sorted as primitive
 * keys instead of boxed indices.</p>
 */
public final class MobQuadSorter implements AutoCloseable
{
    private static final ThreadLocal<MobQuadSorter> ACTIVE = new ThreadLocal<>();
    private static final ThreadLocal<MobQuadSorter> INSTANCE = ThreadLocal.withInitial(MobQuadSorter::new);

    private final Map<VertexConsumer, Recorder> recorders = new IdentityHashMap<>();
    private final List<VertexConsumer> order = new ArrayList<>();
    private final List<Recorder> pool = new ArrayList<>();
    private final Matrix4f modelView = new Matrix4f();
    private final Vector3f center = new Vector3f();
    private int used;

    private MobQuadSorter()
    {}

    /** Starts sorting the model parts drawn on this thread until {@link #close()}. */
    public static MobQuadSorter begin()
    {
        MobQuadSorter sorter = INSTANCE.get();

        sorter.recorders.clear();
        sorter.order.clear();
        sorter.used = 0;

        ACTIVE.set(sorter);

        return sorter;
    }

    /** @return what a model part should write its quads into: a recorder while a sorter is active, otherwise {@code real} */
    public static VertexConsumer intercept(VertexConsumer real)
    {
        MobQuadSorter sorter = ACTIVE.get();

        return sorter == null ? real : sorter.recorderFor(real);
    }

    /**
     * Marks that a cuboid starts writing into {@code vertices}, so the quads it writes can be told apart from the ones of the
     * cuboid before it. Does nothing when {@code vertices} is not a recorder (no sorter is active, or the part is not sorted).
     */
    public static void beginCuboid(VertexConsumer vertices)
    {
        if (vertices instanceof Recorder recorder)
        {
            recorder.beginGroup();
        }
    }

    /** Writes what the active sorter has recorded, if there is one. */
    public static void flushActive()
    {
        MobQuadSorter sorter = ACTIVE.get();

        if (sorter != null && !sorter.order.isEmpty())
        {
            sorter.flush();
        }
    }

    private Recorder recorderFor(VertexConsumer real)
    {
        Recorder recorder = this.recorders.get(real);

        if (recorder == null)
        {
            if (this.used == this.pool.size())
            {
                this.pool.add(new Recorder());
            }

            recorder = this.pool.get(this.used);
            this.used += 1;

            recorder.reset();
            this.recorders.put(real, recorder);
            this.order.add(real);
        }

        return recorder;
    }

    /**
     * Writes the recorded quads into their buffers, farthest first. The buffers must still be open: the provider
     * closes the one of a layer when another layer is asked for, so it flushes before that.
     */
    public void flush()
    {
        if (!this.order.isEmpty())
        {
            this.flush(RenderSystem.getModelViewMatrix());
        }
    }

    /** @param modelView the matrix that takes the recorded positions to eye space */
    public void flush(Matrix4fc modelView)
    {
        if (this.order.isEmpty())
        {
            return;
        }

        this.modelView.set(modelView);

        for (int i = 0; i < this.order.size(); i++)
        {
            VertexConsumer real = this.order.get(i);

            this.recorders.get(real).replay(real, this.modelView, this.center);
        }

        this.recorders.clear();
        this.order.clear();
        this.used = 0;
    }

    @Override
    public void close()
    {
        ACTIVE.remove();
        this.recorders.clear();
        this.order.clear();
        this.used = 0;
    }

    /** The vertices a model part wrote, in order; four to a quad. */
    private static final class Recorder implements VertexConsumer
    {
        private static final int FLOATS = 8;
        private static final int INTS = 8;

        private float[] floats = new float[FLOATS * 256];
        private int[] ints = new int[INTS * 256];
        private long[] keys = new long[64];
        /* The vertex where each cuboid starts, in the order they were written; a cuboid ends where the next one starts. */
        private int[] groups = new int[16];
        private int groupCount;
        private int count = -1;

        private void reset()
        {
            this.count = -1;
            this.groupCount = 0;
        }

        private void beginGroup()
        {
            int start = this.count + 1;

            /* A cuboid that wrote nothing is replaced by the one that follows it. */
            if (this.groupCount > 0 && this.groups[this.groupCount - 1] == start)
            {
                return;
            }

            if (this.groupCount == this.groups.length)
            {
                this.groups = Arrays.copyOf(this.groups, this.groups.length * 2);
            }

            this.groups[this.groupCount] = start;
            this.groupCount += 1;
        }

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

        private void replay(VertexConsumer target, Matrix4f modelView, Vector3f center)
        {
            int vertices = this.count + 1;
            int quads = vertices / 4;

            if (this.keys.length < quads)
            {
                this.keys = new long[Math.max(quads, this.keys.length * 2)];
            }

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

                /* The bits of a non-negative float grow with the float, so the squared distance sorts as an int; the low half holds
                 * the inverse of the index, so among equal distances the earlier quad has the larger key. Sorted ascending and read
                 * from the end: farthest first, and quads at the same distance keep the order the model wrote them in. */
                float distance = center.x * center.x + center.y * center.y + center.z * center.z;

                this.keys[quad] = (long) Float.floatToIntBits(distance) << 32 | (0xFFFFFFFFL - quad);
            }

            Arrays.sort(this.keys, 0, quads);

            for (int i = quads - 1; i >= 0; i--)
            {
                int quad = (int) (0xFFFFFFFFL - (this.keys[i] & 0xFFFFFFFFL));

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
