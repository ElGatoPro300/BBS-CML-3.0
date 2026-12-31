package mchorse.bbs_mod.modifiers.bevel;

import mchorse.bbs_mod.cubic.round.QuadBox;

import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Takes the vertices of some quads, finds the boxes among them and writes them with their edges rounded; the rest goes as it came. The quads go out in the order they came, so the ones that were
 * sorted go on sorted. What a vertex has besides its place and its normal is mixed from the ones of the quad. Everything waits for {@link #flush}.
 */
public final class RoundingVertexConsumer implements VertexConsumer
{
    private static final int COLOR = 1;
    private static final int TEXTURE = 2;
    private static final int OVERLAY = 4;
    private static final int LIGHT = 8;
    private static final int NORMAL = 16;
    private static final int GLINT = 32;

    /** Red, green, blue, alpha, then the two numbers of the overlay and the two of the light. */
    private static final int NUMBERS = 8;
    /** The place in the texture and the one in the glint. */
    private static final int UVS = 4;
    /** How many quads after the first one of a box its others can be. */
    private static final int WINDOW = 256;

    private final VertexConsumer consumer;
    private final EdgeAmount amount;
    private final List<Vector3f> positions = new ArrayList<>();
    private final List<Vector3f> normals = new ArrayList<>();
    private float[] uvs = new float[UVS * 24];
    private int[] numbers = new int[NUMBERS * 24];
    /** What was said of the vertices. */
    private int has;

    public RoundingVertexConsumer(VertexConsumer consumer, EdgeAmount amount)
    {
        this.consumer = consumer;
        this.amount = amount;
    }

    /** Writes all there is. Without it nothing is drawn. */
    public void flush()
    {
        if (this.positions.isEmpty())
        {
            return;
        }

        QuadBox[] boxes = QuadBox.find(this.positions, this.normals, WINDOW);

        for (int quad = 0; quad < boxes.length; quad++)
        {
            int first = quad * 4;
            QuadBox box = boxes[quad];
            boolean rounded = box != null && box.round(quad, this.normals.get(first), this.amount.toForm(), this.amount.radius(), this.amount.segments(), (position, normal, weights) ->
                this.write(position, normal, first, weights));

            for (int corner = 0; !rounded && corner < 4; corner++)
            {
                float[] weights = new float[4];

                weights[corner] = 1F;
                this.write(this.positions.get(first + corner), this.normals.get(first + corner), first, weights);
            }
        }

        this.positions.clear();
        this.normals.clear();
        this.has = 0;
    }

    /** One statement per call and never a chain: some consumers give back the one they wrap. */
    private void write(Vector3f position, Vector3f normal, int first, float[] weights)
    {
        this.consumer.addVertex(position.x, position.y, position.z);

        if ((this.has & COLOR) != 0)
        {
            this.consumer.setColor(this.mix(0, first, weights), this.mix(1, first, weights), this.mix(2, first, weights), this.mix(3, first, weights));
        }

        if ((this.has & TEXTURE) != 0)
        {
            this.consumer.setUv(this.mixUv(0, first, weights), this.mixUv(1, first, weights));
        }

        if ((this.has & OVERLAY) != 0)
        {
            this.consumer.setUv1(this.mix(4, first, weights), this.mix(5, first, weights));
        }

        if ((this.has & LIGHT) != 0)
        {
            this.consumer.setUv2(this.mix(6, first, weights), this.mix(7, first, weights));
        }

        if ((this.has & GLINT) != 0)
        {
            this.consumer.setUv3(this.mixUv(2, first, weights), this.mixUv(3, first, weights));
        }

        if ((this.has & NORMAL) != 0)
        {
            this.consumer.setNormal(normal.x, normal.y, normal.z);
        }
    }

    private int mix(int number, int first, float[] weights)
    {
        float value = 0F;

        for (int i = 0; i < 4; i++)
        {
            value += this.numbers[(first + i) * NUMBERS + number] * weights[i];
        }

        return Math.round(value);
    }

    private float mixUv(int axis, int first, float[] weights)
    {
        float value = 0F;

        for (int i = 0; i < 4; i++)
        {
            value += this.uvs[(first + i) * UVS + axis] * weights[i];
        }

        return value;
    }

    private int set(int what, int number, int value)
    {
        this.numbers[Math.max(this.positions.size() - 1, 0) * NUMBERS + number] = value;

        return what;
    }

    private int setUv(int what, int axis, float u, float v)
    {
        int at = Math.max(this.positions.size() - 1, 0) * UVS + axis;

        this.uvs[at] = u;
        this.uvs[at + 1] = v;

        return what;
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z)
    {
        this.positions.add(new Vector3f(x, y, z));
        this.normals.add(new Vector3f());

        int size = this.positions.size();

        if (size * UVS > this.uvs.length)
        {
            this.uvs = Arrays.copyOf(this.uvs, this.uvs.length * 2);
            this.numbers = Arrays.copyOf(this.numbers, this.numbers.length * 2);
        }

        return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha)
    {
        this.has |= this.set(COLOR, 0, red) | this.set(COLOR, 1, green) | this.set(COLOR, 2, blue) | this.set(COLOR, 3, alpha);

        return this;
    }

    @Override
    public VertexConsumer setColor(int argb)
    {
        return this.setColor(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, argb >>> 24);
    }

    @Override
    public VertexConsumer setLineWidth(float width)
    {
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v)
    {
        this.has |= this.setUv(TEXTURE, 0, u, v);

        return this;
    }

    @Override
    public VertexConsumer setUv3(float u, float v)
    {
        this.has |= this.setUv(GLINT, 2, u, v);

        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v)
    {
        this.has |= this.set(OVERLAY, 4, u) | this.set(OVERLAY, 5, v);

        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v)
    {
        this.has |= this.set(LIGHT, 6, u) | this.set(LIGHT, 7, v);

        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z)
    {
        if (!this.normals.isEmpty())
        {
            this.normals.get(this.normals.size() - 1).set(x, y, z);
        }

        this.has |= NORMAL;

        return this;
    }
}
