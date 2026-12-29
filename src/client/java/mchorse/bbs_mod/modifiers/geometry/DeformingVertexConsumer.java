package mchorse.bbs_mod.modifiers.geometry;

import mchorse.bbs_mod.client.rendering.holes.HoleBatch;
import mchorse.bbs_mod.client.rendering.holes.HoleTarget;
import mchorse.bbs_mod.client.rendering.holes.Spots;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryQuads;

import net.minecraft.util.ARGB;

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
    private static final int EXTRA_TEXTURE = 32;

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
    /** Whether all the vertices need an overlay, for their place to be in it. */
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
    /** The second coordinates of the texture, which a trim or a glint can have. */
    private final float[] extraUvs = new float[8];
    private final int[] numbers = new int[NUMBERS * 4];
    private final Vector3f position = new Vector3f();
    private final Vector3f normal = new Vector3f();
    /** The vertices of the quad there are already, and what was said of them. */
    private int count;
    private int has;

    private static float mixUv(float[] uvs, int axis, float[] weights)
    {
        return uvs[axis] * weights[0] + uvs[2 + axis] * weights[1] + uvs[4 + axis] * weights[2] + uvs[6 + axis] * weights[3];
    }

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

    /** Writes the quad there is if it is whole: without a normal nothing says that its last vertex ended. */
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
        this.buffer.addVertex(position.x, position.y, position.z);
        this.written += 1;

        if ((this.has & COLOR) != 0)
        {
            this.buffer.setColor(this.mix(0, weights), this.mix(1, weights), this.mix(2, weights), this.mix(3, weights));
        }

        if ((this.has & TEXTURE) != 0)
        {
            this.buffer.setUv(mixUv(this.uvs, 0, weights), mixUv(this.uvs, 1, weights));
        }

        if ((this.has & OVERLAY) != 0 || this.placed)
        {
            boolean told = this.spots != null && this.slot == OVERLAY;
            int spot = told ? this.spots.at(weights) : 0;

            this.buffer.setUv1(told ? spot & 0xFFFF : this.mix(4, weights), told ? spot >>> 16 : this.mix(5, weights));
        }

        if ((this.has & LIGHT) != 0)
        {
            boolean told = this.spots != null && this.slot == LIGHT;
            int spot = told ? this.spots.at(weights) : 0;

            this.buffer.setUv2(told ? spot & 0xFFFF : this.mix(6, weights), told ? spot >>> 16 : this.mix(7, weights));
        }

        if ((this.has & EXTRA_TEXTURE) != 0)
        {
            this.buffer.setUv3(mixUv(this.extraUvs, 0, weights), mixUv(this.extraUvs, 1, weights));
        }

        if ((this.has & NORMAL) != 0)
        {
            this.buffer.setNormal(normal.x, normal.y, normal.z);
        }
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

    /** Where the numbers of the vertex that is being written start. */
    private int current()
    {
        return (Math.max(this.count, 1) - 1) * NUMBERS;
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z)
    {
        this.flush();
        this.positions[this.count].set(x, y, z);
        this.count += 1;

        return this;
    }

    @Override
    public VertexConsumer setColor(int color)
    {
        return this.setColor(ARGB.red(color), ARGB.green(color), ARGB.blue(color), ARGB.alpha(color));
    }

    /** Only faces come here. */
    @Override
    public VertexConsumer setLineWidth(float width)
    {
        return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha)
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
    public VertexConsumer setUv(float u, float v)
    {
        int at = this.current() / NUMBERS * 2;

        this.uvs[at] = u;
        this.uvs[at + 1] = v;
        this.has |= TEXTURE;

        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v)
    {
        this.numbers[this.current() + 4] = u;
        this.numbers[this.current() + 5] = v;
        this.has |= OVERLAY;

        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v)
    {
        this.numbers[this.current() + 6] = u;
        this.numbers[this.current() + 7] = v;
        this.has |= LIGHT;

        return this;
    }

    @Override
    public VertexConsumer setUv3(float u, float v)
    {
        int at = this.current() / NUMBERS * 2;

        this.extraUvs[at] = u;
        this.extraUvs[at + 1] = v;
        this.has |= EXTRA_TEXTURE;

        return this;
    }

    /** The last thing the game says of a vertex, so the quad is whole with the fourth. */
    @Override
    public VertexConsumer setNormal(float x, float y, float z)
    {
        this.normals[this.current() / NUMBERS].set(x, y, z);
        this.has |= NORMAL;
        this.flush();

        return this;
    }
}
