package mchorse.bbs_mod.forms.renderers.mob;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;

import org.joml.Matrix4fc;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.BitSet;

/**
 * Tells which cuboids of a mob a draw writes, so a translucent mob can be queued as one entry per cuboid and be sorted against
 * the other soft forms by the distance of each. Every draw of a mob goes through its model parts in the same order, so a cuboid
 * is told apart by how many have been started since {@link #restart()}: the same index is the same cuboid in every draw.
 *
 * <p>There are three kinds: a {@link #probe()} measures where each cuboid is (it draws nothing, its provider is a sink), a
 * {@link #piece(int)} draws one cuboid and none of the rest of the mob, and the {@link #rest()} draws everything that is not a
 * cuboid (held items, shadow) and no cuboid. While none is open every cuboid is drawn as usual.</p>
 */
public final class MobCuboidFilter implements AutoCloseable
{
    private static final ThreadLocal<MobCuboidFilter> ACTIVE = new ThreadLocal<>();

    private final BitSet cuboids;
    private final boolean others;
    private final boolean probing;
    private final Sink sink = new Sink();

    private float[] sums = new float[3 * 32];
    private int[] counts = new int[32];
    private int next;
    private int current = -1;
    private boolean inside;
    private boolean replaying;

    private MobCuboidFilter(BitSet cuboids, boolean others, boolean probing)
    {
        this.cuboids = cuboids;
        this.others = others;
        this.probing = probing;
    }

    /** Measures every cuboid of a draw whose geometry goes to {@link #provider()}. */
    public static MobCuboidFilter probe()
    {
        return new MobCuboidFilter(null, true, true);
    }

    /** Draws the cuboid with this index and nothing else of the mob. */
    public static MobCuboidFilter piece(int index)
    {
        BitSet set = new BitSet();

        set.set(index);

        return new MobCuboidFilter(set, false, false);
    }

    /** Draws what is not a cuboid, and no cuboid. */
    public static MobCuboidFilter rest()
    {
        return new MobCuboidFilter(new BitSet(), true, false);
    }

    /** Starts counting cuboids again: a draw of the mob that goes through its model parts a second time. */
    public static void restart()
    {
        MobCuboidFilter filter = ACTIVE.get();

        if (filter != null)
        {
            filter.next = 0;
            filter.inside = false;
        }
    }

    /** @return whether the cuboid that starts now must be drawn */
    public static boolean begin()
    {
        MobCuboidFilter filter = ACTIVE.get();

        if (filter == null)
        {
            return true;
        }

        int index = filter.next;

        filter.next += 1;

        if (filter.cuboids != null && !filter.cuboids.get(index))
        {
            return false;
        }

        filter.inside = true;
        filter.current = index;

        return true;
    }

    public static void end()
    {
        MobCuboidFilter filter = ACTIVE.get();

        if (filter != null)
        {
            filter.inside = false;
        }
    }

    /** The quads that a sorter writes back are the ones of cuboids, even though the cuboid they came from has ended. */
    public static void replaying(boolean replaying)
    {
        MobCuboidFilter filter = ACTIVE.get();

        if (filter != null)
        {
            filter.replaying = replaying;
        }
    }

    /** @return {@code buffer}, or a consumer of it that lets through only what the cuboids of the open piece write */
    public static VertexConsumer gate(VertexConsumer buffer)
    {
        MobCuboidFilter filter = ACTIVE.get();

        return filter == null || filter.others ? buffer : new Gated(filter, buffer);
    }

    public MobCuboidFilter open()
    {
        ACTIVE.set(this);

        this.next = 0;
        this.inside = false;

        return this;
    }

    @Override
    public void close()
    {
        ACTIVE.remove();
    }

    /** What a probed draw writes into: it keeps where the vertices of each cuboid are, and nothing else. */
    public VertexConsumerProvider provider()
    {
        return (RenderLayer layer) -> this.sink;
    }

    /** @return how many cuboids the probed draw went through */
    public int cuboidCount()
    {
        return this.next;
    }

    /**
     * @param modelView the matrix that takes the positions of the draw to eye space
     * @return the squared distance from the eye to the center of the cuboid, or -1 when it wrote no vertex
     */
    public double distanceSq(int index, Matrix4fc modelView)
    {
        if (index >= this.counts.length || this.counts[index] == 0)
        {
            return -1D;
        }

        float count = this.counts[index];
        Vector3f center = modelView.transformPosition(this.sums[index * 3] / count, this.sums[index * 3 + 1] / count, this.sums[index * 3 + 2] / count, new Vector3f());

        return center.x * center.x + center.y * center.y + center.z * center.z;
    }

    private void measure(float x, float y, float z)
    {
        if (!this.probing || !this.inside)
        {
            return;
        }

        if (this.current >= this.counts.length)
        {
            this.counts = Arrays.copyOf(this.counts, this.counts.length * 2);
            this.sums = Arrays.copyOf(this.sums, this.sums.length * 2);
        }

        this.sums[this.current * 3] += x;
        this.sums[this.current * 3 + 1] += y;
        this.sums[this.current * 3 + 2] += z;
        this.counts[this.current] += 1;
    }

    private final class Sink implements VertexConsumer
    {
        @Override
        public VertexConsumer vertex(float x, float y, float z)
        {
            MobCuboidFilter.this.measure(x, y, z);

            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha)
        {
            return this;
        }

        @Override
        public VertexConsumer texture(float u, float v)
        {
            return this;
        }

        @Override
        public VertexConsumer overlay(int u, int v)
        {
            return this;
        }

        @Override
        public VertexConsumer light(int u, int v)
        {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z)
        {
            return this;
        }
    }

    /** Writes into its buffer only while a cuboid of the piece is drawing, or while a sorter writes back what the cuboids recorded. */
    private static final class Gated implements VertexConsumer
    {
        private final MobCuboidFilter filter;
        private final VertexConsumer target;

        private Gated(MobCuboidFilter filter, VertexConsumer target)
        {
            this.filter = filter;
            this.target = target;
        }

        private boolean open()
        {
            return this.filter.inside || this.filter.replaying;
        }

        /* Statement style: some consumers return their delegate from the setters. */
        @Override
        public VertexConsumer vertex(float x, float y, float z)
        {
            if (this.open())
            {
                this.target.vertex(x, y, z);
            }

            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha)
        {
            if (this.open())
            {
                this.target.color(red, green, blue, alpha);
            }

            return this;
        }

        @Override
        public VertexConsumer texture(float u, float v)
        {
            if (this.open())
            {
                this.target.texture(u, v);
            }

            return this;
        }

        @Override
        public VertexConsumer overlay(int u, int v)
        {
            if (this.open())
            {
                this.target.overlay(u, v);
            }

            return this;
        }

        @Override
        public VertexConsumer light(int u, int v)
        {
            if (this.open())
            {
                this.target.light(u, v);
            }

            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z)
        {
            if (this.open())
            {
                this.target.normal(x, y, z);
            }

            return this;
        }
    }
}
