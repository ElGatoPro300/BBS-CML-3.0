package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.client.rendering.holes.HoleBatch;
import mchorse.bbs_mod.client.rendering.holes.HoleTarget;
import mchorse.bbs_mod.client.rendering.holes.PlacedLayer;
import mchorse.bbs_mod.client.rendering.holes.Spots;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.platform.VertexSink;
import mchorse.bbs_mod.platform.Vertices;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix4fc;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The geometry of a mob, recorded once so a translucent mob can be queued as one entry per cuboid and be sorted against the other
 * soft forms by the distance of each, without drawing the model again for every piece. A capture is a draw of the mob whose provider
 * is {@link #provider()}: each layer the mob asks for becomes a segment that keeps the vertices written to it, and each vertex is
 * tagged with the cuboid that wrote it (a model part reports where a cuboid starts and ends through {@link #cuboidStart()}), or with
 * -1 when it is not a cuboid (a held item, the shadow). {@link #replay} then writes the vertices of one cuboid, or of the rest, into
 * the real provider, which applies the tint, the layer hooks and the glint as it does for the mob drawn live.
 *
 * <p>Segments are pooled per thread and keep their capacity, so a warm capture does not allocate; they go back to the pool when the
 * last entry that replays the capture calls {@link #release()}.</p>
 */
public final class MobCapture implements AutoCloseable
{
    private static final ThreadLocal<MobCapture> ACTIVE = new ThreadLocal<>();
    private static final ThreadLocal<ArrayDeque<Segment>> POOL = ThreadLocal.withInitial(ArrayDeque::new);

    private final List<Segment> segments = new ArrayList<>();
    /** The bone each cuboid belongs to, by the index of the cuboid ({@code null} when it is of no bone) */
    private final List<String> bones = new ArrayList<>();

    private float[] sums = new float[3 * 32];
    private int[] counts = new int[32];
    private int next;
    private int current = -1;
    private boolean inside;
    private int pending;

    /** Called by a model part right before a cuboid writes its quads. */
    public static void cuboidStart(ModelPart part)
    {
        if (MobFaceRecorder.isTagging())
        {
            MobFaceRecorder.cuboid(MobPoseRenderContext.boneOf(part));
        }

        MobCapture capture = ACTIVE.get();

        if (capture != null)
        {
            capture.current = capture.next;
            capture.next += 1;
            capture.inside = true;
            capture.bones.add(MobPoseRenderContext.boneOf(part));
        }
    }

    public static void cuboidEnd()
    {
        if (MobFaceRecorder.isTagging())
        {
            MobFaceRecorder.cuboid(null);
        }

        MobCapture capture = ACTIVE.get();

        if (capture != null)
        {
            capture.inside = false;
        }
    }

    /** Makes the draws of this thread record into this capture until {@link #close()}. */
    public MobCapture open()
    {
        ACTIVE.set(this);

        return this;
    }

    @Override
    public void close()
    {
        ACTIVE.remove();
    }

    /** What the draw to capture writes into. */
    public MultiBufferSource provider()
    {
        return (RenderType layer) ->
        {
            Segment segment = POOL.get().poll();

            if (segment == null)
            {
                segment = new Segment();
            }

            segment.start(this, layer);
            this.segments.add(segment);
            HoleTarget.note(PlacedLayer.of(layer), segment.holes);

            return segment;
        };
    }

    /** @return the bone the cuboid belongs to, or {@code null} for none (and for what is not a cuboid, -1) */
    public String boneOf(int piece)
    {
        return piece >= 0 && piece < this.bones.size() ? this.bones.get(piece) : null;
    }

    /** @return how many cuboids the captured draw went through */
    public int cuboidCount()
    {
        return this.next;
    }

    /** @return whether any vertex of the capture belongs to {@code piece} (-1 is what is not a cuboid) */
    public boolean has(int piece)
    {
        for (Segment segment : this.segments)
        {
            if (segment.has(piece))
            {
                return true;
            }
        }

        return false;
    }

    /**
     * @param modelView the matrix that takes the captured positions to eye space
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

    /** @param entries how many times {@link #release()} will be called before the segments go back to the pool */
    public void retain(int entries)
    {
        this.pending = entries;
    }

    public void release()
    {
        this.pending -= 1;

        if (this.pending <= 0)
        {
            this.recycle();
        }
    }

    public void recycle()
    {
        ArrayDeque<Segment> pool = POOL.get();

        for (Segment segment : this.segments)
        {
            pool.push(segment);
        }

        this.segments.clear();
        this.bones.clear();
    }

    /**
     * Writes the vertices of {@code piece} (a cuboid, or -1 for the rest) into the layers they were written to.
     *
     * @param baseLight the light the mob was captured with; the quads that have it are written with {@code light} instead, the
     *                  others (a layer that glows) keep their own
     * @param sorted    whether the quads of a cuboid go through the sorter that is open, to be written back to front
     */
    public void replay(MultiBufferSource consumers, int piece, int baseLight, int light, boolean sorted)
    {
        for (Segment segment : this.segments)
        {
            if (!segment.has(piece))
            {
                continue;
            }

            HoleTarget.take();

            VertexConsumer buffer = consumers instanceof CustomVertexConsumerProvider custom ? custom.getBuffer(segment.layer, !segment.holes.isEmpty()) : consumers.getBuffer(segment.layer);
            VertexConsumer target = sorted && piece >= 0 ? MobQuadSorter.intercept(buffer) : buffer;

            segment.group(HoleTarget.take(), baseLight, light);
            segment.write(target, piece, baseLight, light);
        }
    }

    private void measure(int tag, float x, float y, float z)
    {
        if (tag < 0)
        {
            return;
        }

        if (tag >= this.counts.length)
        {
            this.counts = Arrays.copyOf(this.counts, this.counts.length * 2);
            this.sums = Arrays.copyOf(this.sums, this.sums.length * 2);
        }

        this.sums[tag * 3] += x;
        this.sums[tag * 3 + 1] += y;
        this.sums[tag * 3 + 2] += z;
        this.counts[tag] += 1;
    }

    /** The vertices written to one request of a layer, in order, and the runs of them that belong to the same cuboid. */
    private static final class Segment extends VertexSink
    {
        private static final int FLOATS = 10;
        private static final int INTS = 8;
        private static final int COLOR = 1;
        private static final int TEXTURE = 2;
        private static final int OVERLAY = 4;
        private static final int LIGHT = 8;
        private static final int NORMAL = 16;
        private static final int GLINT = 32;

        private MobCapture capture;
        private RenderType layer;
        private float[] floats = new float[FLOATS * 64];
        private int[] ints = new int[INTS * 64];
        private int[] runTags = new int[8];
        private int[] runStarts = new int[8];
        private int runs;
        private int count;
        private int seen;
        /** Whether their places are in the light, and not in the overlay. */
        private boolean lit;
        /** The holes of its quads, and where they are in the buffer they are going to; {@code null} when they cannot have them there. */
        private HoleBatch holes;
        private HoleBatch.Taken taken;
        /** Whether the buffer they are going to has the overlay after all the rest, in the versions where the order matters. */
        private boolean placed;

        private void start(MobCapture capture, RenderType layer)
        {
            this.capture = capture;
            this.layer = layer;
            this.runs = 0;
            this.count = 0;
            this.seen = 0;
            this.holes = new HoleBatch();
            this.taken = null;
            this.placed = false;
            this.lit = HoleBatch.laneOf(layer) == HoleBatch.Lane.LIT;
        }

        /** Gives the holes to the buffer the quads are going to. */
        private void group(HoleTarget target, int baseLight, int light)
        {
            boolean fits = !this.holes.isEmpty() && target != null && target.lane() == (this.lit ? HoleBatch.Lane.LIT : HoleBatch.Lane.HOLED);

            this.placed = Vertices.ORDERED && target != null && target.needsPlace();
            this.taken = fits ? target.open().take(this.holes, (overlay) -> this.lit && overlay == baseLight ? light : overlay) : null;
        }

        /** @return the overlay of a vertex, or the light of one of a text, as it goes to the buffer: they can be its place */
        private int place(int u, int v, int baseLight, int light)
        {
            if (this.holes.isEmpty() || !Spots.isSpot(u, v))
            {
                return u & 0xFFFF | v << 16;
            }

            int place = this.taken == null ? -1 : this.taken.at(u, v);
            int overlay = this.holes.overlayOf(Spots.groupOf(u, v));

            return place != -1 ? place : this.lit && overlay == baseLight ? light : overlay;
        }

        private boolean has(int piece)
        {
            for (int i = 0; i < this.runs; i++)
            {
                if (this.runTags[i] == piece)
                {
                    return true;
                }
            }

            return false;
        }

        private void write(VertexConsumer target, int piece, int baseLight, int light)
        {
            boolean override = light != baseLight;
            int baseU = baseLight & 0xFFFF;
            int baseV = baseLight >> 16 & 0xFFFF;

            for (int run = 0; run < this.runs; run++)
            {
                if (this.runTags[run] != piece)
                {
                    continue;
                }

                int end = run + 1 < this.runs ? this.runStarts[run + 1] : this.count;

                for (int vertex = this.runStarts[run]; vertex < end; vertex++)
                {
                    int f = vertex * FLOATS;
                    int i = vertex * INTS;

                    Vertices.position(target, this.floats[f], this.floats[f + 1], this.floats[f + 2]);

                    if ((this.seen & COLOR) != 0)
                    {
                        Vertices.color(target, this.ints[i], this.ints[i + 1], this.ints[i + 2], this.ints[i + 3]);
                    }

                    if ((this.seen & TEXTURE) != 0)
                    {
                        Vertices.texture(target, this.floats[f + 3], this.floats[f + 4]);
                    }

                    if ((this.seen & GLINT) != 0)
                    {
                        Vertices.glintTexture(target, this.floats[f + 8], this.floats[f + 9]);
                    }

                    if ((this.seen & OVERLAY) != 0 && !this.placed)
                    {
                        this.writeOverlay(target, i, baseLight, light);
                    }

                    if ((this.seen & LIGHT) != 0)
                    {
                        boolean replaced = override && this.ints[i + 6] == baseU && this.ints[i + 7] == baseV;
                        int lightmap = replaced ? light : this.lit ? this.place(this.ints[i + 6], this.ints[i + 7], baseLight, light) : this.ints[i + 6] & 0xFFFF | this.ints[i + 7] << 16;

                        Vertices.light(target, lightmap & 0xFFFF, lightmap >>> 16);
                    }

                    if ((this.seen & NORMAL) != 0)
                    {
                        Vertices.normal(target, this.floats[f + 5], this.floats[f + 6], this.floats[f + 7]);
                    }

                    if (this.placed)
                    {
                        this.writeOverlay(target, i, baseLight, light);
                    }

                    Vertices.end(target);
                }
            }
        }

        private void writeOverlay(VertexConsumer target, int i, int baseLight, int light)
        {
            int overlay = this.lit ? this.ints[i + 4] & 0xFFFF | this.ints[i + 5] << 16 : this.place(this.ints[i + 4], this.ints[i + 5], baseLight, light);

            Vertices.overlay(target, overlay & 0xFFFF, overlay >>> 16);
        }

        @Override
        protected void onPosition(float x, float y, float z)
        {
            int tag = this.capture.inside ? this.capture.current : -1;
            int vertex = this.count;

            if ((vertex + 1) * FLOATS > this.floats.length)
            {
                this.floats = Arrays.copyOf(this.floats, this.floats.length * 2);
                this.ints = Arrays.copyOf(this.ints, this.ints.length * 2);
            }

            if (this.runs == 0 || this.runTags[this.runs - 1] != tag)
            {
                if (this.runs == this.runTags.length)
                {
                    this.runTags = Arrays.copyOf(this.runTags, this.runs * 2);
                    this.runStarts = Arrays.copyOf(this.runStarts, this.runs * 2);
                }

                this.runTags[this.runs] = tag;
                this.runStarts[this.runs] = vertex;
                this.runs += 1;
            }

            this.floats[vertex * FLOATS] = x;
            this.floats[vertex * FLOATS + 1] = y;
            this.floats[vertex * FLOATS + 2] = z;
            /* Not all the quads of a layer have to say it */
            this.ints[vertex * INTS + 4] = OverlayTexture.NO_OVERLAY & 0xFFFF;
            this.ints[vertex * INTS + 5] = OverlayTexture.NO_OVERLAY >>> 16;
            this.count += 1;
            this.capture.measure(tag, x, y, z);
        }

        @Override
        protected void onColor(int red, int green, int blue, int alpha)
        {
            int i = (this.count - 1) * INTS;

            this.ints[i] = red;
            this.ints[i + 1] = green;
            this.ints[i + 2] = blue;
            this.ints[i + 3] = alpha;
            this.seen |= COLOR;
        }

        @Override
        protected void onTexture(float u, float v)
        {
            int f = (this.count - 1) * FLOATS;

            this.floats[f + 3] = u;
            this.floats[f + 4] = v;
            this.seen |= TEXTURE;
        }

        @Override
        protected void onGlintTexture(float u, float v)
        {
            int f = (this.count - 1) * FLOATS;

            this.floats[f + 8] = u;
            this.floats[f + 9] = v;
            this.seen |= GLINT;
        }

        @Override
        protected void onOverlay(int u, int v)
        {
            int i = (this.count - 1) * INTS;

            this.ints[i + 4] = u;
            this.ints[i + 5] = v;
            this.seen |= OVERLAY;
        }

        @Override
        protected void onLight(int u, int v)
        {
            int i = (this.count - 1) * INTS;

            this.ints[i + 6] = u;
            this.ints[i + 7] = v;
            this.seen |= LIGHT;
        }

        @Override
        protected void onNormal(float x, float y, float z)
        {
            int f = (this.count - 1) * FLOATS;

            this.floats[f + 5] = x;
            this.floats[f + 6] = y;
            this.floats[f + 7] = z;
            this.seen |= NORMAL;
        }
    }
}
