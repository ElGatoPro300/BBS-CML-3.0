package mchorse.bbs_mod.modifiers.geometry;

import net.minecraft.client.render.VertexConsumer;

import org.joml.Vector3f;

/**
 * Takes the vertices of some quads, and writes the quads as a {@link GeometryStream} leaves them: maybe more of them. What a vertex has besides its place and
 * its normal is mixed from the ones of the quad. It is not a writer of Sodium, so while it is there everything comes vertex by vertex.
 */
final class DeformingVertexConsumer implements VertexConsumer
{
    private static final int COLOR = 1;
    private static final int TEXTURE = 2;
    private static final int OVERLAY = 4;
    private static final int LIGHT = 8;
    private static final int NORMAL = 16;

    /** Red, green, blue, alpha, then the two numbers of the overlay and the two of the light. */
    private static final int NUMBERS = 8;

    private final VertexConsumer consumer;
    private final GeometryStream stream;
    private final Vector3f[] positions = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
    private final Vector3f[] normals = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
    private final float[] uvs = new float[8];
    private final int[] numbers = new int[NUMBERS * 4];
    private final Vector3f position = new Vector3f();
    private final Vector3f normal = new Vector3f();
    /** The vertices of the quad there are already, and what was said of them. */
    private int count;
    private int has;

    DeformingVertexConsumer(VertexConsumer consumer, GeometryStream stream)
    {
        this.consumer = consumer;
        this.stream = stream;
    }

    void flush()
    {
        if (this.count < 4)
        {
            return;
        }

        for (int i = 0; i < 4; i++)
        {
            this.stream.toFaces(this.positions[i], this.normals[i]);
            this.stream.quads().corner(i, this.positions[i], this.normals[i], this.uvs[i * 2], this.uvs[i * 2 + 1]);
        }

        this.count = 0;
        this.stream.quads().write(this::write);
        this.has = 0;

        for (Vector3f normal : this.normals)
        {
            normal.zero();
        }
    }

    /** One statement per call and never a chain: some consumers give back the one they wrap. */
    private void write(float x, float y, float z, float normalX, float normalY, float normalZ, float[] weights)
    {
        this.stream.toDraw(this.position.set(x, y, z), this.normal.set(normalX, normalY, normalZ));
        this.consumer.vertex(this.position.x, this.position.y, this.position.z);

        if ((this.has & COLOR) != 0)
        {
            this.consumer.color(this.mix(0, weights), this.mix(1, weights), this.mix(2, weights), this.mix(3, weights));
        }

        if ((this.has & TEXTURE) != 0)
        {
            this.consumer.texture(this.mixUv(0, weights), this.mixUv(1, weights));
        }

        if ((this.has & OVERLAY) != 0)
        {
            this.consumer.overlay(this.mix(4, weights), this.mix(5, weights));
        }

        if ((this.has & LIGHT) != 0)
        {
            this.consumer.light(this.mix(6, weights), this.mix(7, weights));
        }

        if ((this.has & NORMAL) != 0)
        {
            this.consumer.normal(this.normal.x, this.normal.y, this.normal.z);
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
    public VertexConsumer vertex(float x, float y, float z)
    {
        this.flush();
        this.positions[this.count].set(x, y, z);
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
    public VertexConsumer texture(float u, float v)
    {
        int at = this.current() / NUMBERS * 2;

        this.uvs[at] = u;
        this.uvs[at + 1] = v;
        this.has |= TEXTURE;

        return this;
    }

    @Override
    public VertexConsumer overlay(int u, int v)
    {
        this.numbers[this.current() + 4] = u;
        this.numbers[this.current() + 5] = v;
        this.has |= OVERLAY;

        return this;
    }

    @Override
    public VertexConsumer light(int u, int v)
    {
        this.numbers[this.current() + 6] = u;
        this.numbers[this.current() + 7] = v;
        this.has |= LIGHT;

        return this;
    }

    /** The last thing the game says of a vertex, so the quad is whole with the fourth. */
    @Override
    public VertexConsumer normal(float x, float y, float z)
    {
        this.normals[this.current() / NUMBERS].set(x, y, z);
        this.has |= NORMAL;
        this.flush();

        return this;
    }
}
