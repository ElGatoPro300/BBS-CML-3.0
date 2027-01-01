package mchorse.bbs_mod.modifiers.geometry;

import mchorse.bbs_mod.client.rendering.holes.HoleBatch;
import mchorse.bbs_mod.client.rendering.holes.HoleTarget;
import mchorse.bbs_mod.client.rendering.holes.Spots;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryQuads;

import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Takes the vertices of some quads, and writes the quads as the {@link GeometryStream} of each one leaves them: maybe more of them. What a vertex has besides its place and
 * its normal is mixed from the ones of the quad. It is not a writer of Sodium, so while it is there everything comes vertex by vertex.
 */
public final class DeformingVertexConsumer implements VertexConsumer
{
    private static final int COLOR = 1;
    private static final int TEXTURE = 2;
    private static final int OVERLAY = 4;
    private static final int LIGHT = 8;
    private static final int NORMAL = 16;

    /** Red, green, blue, alpha, then the two numbers of the overlay and the two of the light. */
    private static final int NUMBERS = 8;
    /** The corners of a quad as they came. */
    private static final float[][] CORNERS = {{1F, 0F, 0F, 0F}, {0F, 1F, 0F, 0F}, {0F, 0F, 1F, 0F}, {0F, 0F, 0F, 1F}};

    private final VertexConsumer consumer;
    private final QuadRoute route;
    /** Where the quads are noted before they are cut, or {@code null}. */
    private final CutQuads cuts;
    /** Where they can have their holes, or {@code null} when they are drawn whole. */
    private final HoleTarget target;
    /** Whether all the vertices need an overlay, for their place to be in it. It is the last thing they are given. */
    private final boolean placed;
    /** Where the quad that is being written is on the picture of its holes, or {@code null}. */
    private Spots spots;
    /** What tells it, of {@link #has}. */
    private int slot;
    private int written;
    /** The ones of the quad that is being written. */
    private GeometryStream stream;
    private VertexConsumer buffer;
    private final Vector3f[] positions = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
    private final Vector3f[] normals = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
    private final float[] uvs = new float[8];
    private final int[] numbers = new int[NUMBERS * 4];
    private final Vector3f position = new Vector3f();
    private final Vector3f normal = new Vector3f();
    /** The vertices of the quad there are already, and what was said of them. */
    private int count;
    private int has;

    /**
     * @param cuts   where the quads are noted before they are cut, or {@code null}
     * @param target where they can have their holes, or {@code null} when they are drawn whole
     */
    public DeformingVertexConsumer(VertexConsumer consumer, QuadRoute route, CutQuads cuts, HoleTarget target)
    {
        this.target = target;
        this.placed = target != null && target.needsPlace();
        this.cuts = cuts;
        this.consumer = consumer;
        this.route = route;
    }

    /** Writes the quad there is if it is whole. */
    public void flush()
    {
        if (this.count < 4)
        {
            return;
        }

        this.count = 0;
        this.stream = this.route.stream();
        this.buffer = this.route.target(this.consumer);
        this.written = 0;

        if (this.cuts != null)
        {
            this.cuts.quad(this.positions[0], this.positions[1], this.positions[2], this.positions[3]);
        }

        if (this.stream == null)
        {
            for (int i = 0; i < 4; i++)
            {
                this.write(this.positions[i], this.normals[i], CORNERS[i]);
            }
        }
        else
        {
            for (int i = 0; i < 4; i++)
            {
                this.stream.toFaces(this.positions[i], this.normals[i]);
                this.stream.quads().corner(i, this.positions[i], this.normals[i], this.uvs[i * 2], this.uvs[i * 2 + 1]);
            }

            this.writeMoved();
        }

        if (this.cuts != null)
        {
            this.cuts.pieces(this.written / 4);
        }

        this.has = 0;

        for (Vector3f normal : this.normals)
        {
            normal.zero();
        }
    }

    /** Writes the quad, that is set already, as the stream leaves it. */
    private void writeMoved()
    {
        GeometryQuads.Apart apart = this.target == null ? null : this.stream.apart();
        HoleBatch.Lane lane = apart == null ? HoleBatch.Lane.WHOLE : this.target.lane();
        int first = lane == HoleBatch.Lane.LIT ? 6 : 4;

        this.slot = lane == HoleBatch.Lane.LIT ? LIGHT : OVERLAY;
        this.spots = lane == HoleBatch.Lane.WHOLE ? null : this.target.open().spotsOf(apart.fitting(), this.numbers[first] & 0xFFFF | this.numbers[first + 1] << 16);
        this.stream.quads().write(this::write);
        this.spots = null;
    }

    private void write(float x, float y, float z, float normalX, float normalY, float normalZ, float[] weights)
    {
        this.stream.toDraw(this.position.set(x, y, z), this.normal.set(normalX, normalY, normalZ));
        this.write(this.position, this.normal, weights);
    }

    /** One statement per call and never a chain: some consumers give back the one they wrap. */
    private void write(Vector3f position, Vector3f normal, float[] weights)
    {
        this.buffer.vertex(position.x, position.y, position.z);
        this.written += 1;

        if ((this.has & COLOR) != 0)
        {
            this.buffer.color(this.mix(0, weights), this.mix(1, weights), this.mix(2, weights), this.mix(3, weights));
        }

        if ((this.has & TEXTURE) != 0)
        {
            this.buffer.uv(this.mixUv(0, weights), this.mixUv(1, weights));
        }

        if ((this.has & OVERLAY) != 0 && !this.placed)
        {
            this.writeOverlay(weights);
        }

        if ((this.has & LIGHT) != 0)
        {
            boolean told = this.spots != null && this.slot == LIGHT;
            int spot = told ? this.spots.at(weights) : 0;

            this.buffer.uv2(told ? spot & 0xFFFF : this.mix(6, weights), told ? spot >>> 16 : this.mix(7, weights));
        }

        if ((this.has & NORMAL) != 0)
        {
            this.buffer.normal(normal.x, normal.y, normal.z);
        }

        if (this.placed)
        {
            this.writeOverlay(weights);
        }

        this.buffer.endVertex();
    }

    private void writeOverlay(float[] weights)
    {
        boolean told = this.spots != null && this.slot == OVERLAY;
        int spot = told ? this.spots.at(weights) : 0;

        this.buffer.overlayCoords(told ? spot & 0xFFFF : this.mix(4, weights), told ? spot >>> 16 : this.mix(5, weights));
    }

    private int mix(int number, float[] weights)
    {
        int first = this.numbers[number];

        if (first == this.numbers[NUMBERS + number] && first == this.numbers[NUMBERS * 2 + number] && first == this.numbers[NUMBERS * 3 + number])
        {
            return first;
        }

        return Math.round(first * weights[0] + this.numbers[NUMBERS + number] * weights[1] + this.numbers[NUMBERS * 2 + number] * weights[2] + this.numbers[NUMBERS * 3 + number] * weights[3]);
    }

    private float mixUv(int axis, float[] weights)
    {
        return this.uvs[axis] * weights[0] + this.uvs[2 + axis] * weights[1] + this.uvs[4 + axis] * weights[2] + this.uvs[6 + axis] * weights[3];
    }

    /** Where the numbers of the vertex that is being written start. */
    private int current()
    {
        return (Math.max(this.count, 1) - 1) * NUMBERS;
    }

    @Override
    public VertexConsumer vertex(double x, double y, double z)
    {
        this.flush();
        this.positions[this.count].set((float) x, (float) y, (float) z);
        this.count += 1;

        return this;
    }

    @Override
    public VertexConsumer color(int red, int green, int blue, int alpha)
    {
        int at = this.current();

        this.numbers[at] = red;
        this.numbers[at + 1] = green;
        this.numbers[at + 2] = blue;
        this.numbers[at + 3] = alpha;
        this.has |= COLOR;

        return this;
    }

    @Override
    public VertexConsumer uv(float u, float v)
    {
        int at = this.current() / NUMBERS * 2;

        this.uvs[at] = u;
        this.uvs[at + 1] = v;
        this.has |= TEXTURE;

        return this;
    }

    @Override
    public VertexConsumer overlayCoords(int u, int v)
    {
        this.numbers[this.current() + 4] = u;
        this.numbers[this.current() + 5] = v;
        this.has |= OVERLAY;

        return this;
    }

    @Override
    public VertexConsumer uv2(int u, int v)
    {
        this.numbers[this.current() + 6] = u;
        this.numbers[this.current() + 7] = v;
        this.has |= LIGHT;

        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z)
    {
        this.normals[this.current() / NUMBERS].set(x, y, z);
        this.has |= NORMAL;

        return this;
    }

    /** The quad is whole with the end of the fourth vertex. */
    @Override
    public void endVertex()
    {
        this.flush();
    }

    @Override
    public void defaultColor(int red, int green, int blue, int alpha)
    {
        this.consumer.defaultColor(red, green, blue, alpha);
    }

    @Override
    public void unsetDefaultColor()
    {
        this.consumer.unsetDefaultColor();
    }
}
