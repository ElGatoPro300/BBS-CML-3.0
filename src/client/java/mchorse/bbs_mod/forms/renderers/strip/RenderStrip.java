package mchorse.bbs_mod.forms.renderers.strip;

import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Arrays;

/**
 * The vertices of something drawn as a strip of triangles (a rope, a bobber, some lines), in the space its points are given in. Whether a triangle takes the color of
 * the vertex that closes it, or goes from one to another, is for who draws it to say ({@link StripDraw}).
 */
public final class RenderStrip
{
    /** The numbers of a vertex: its place and its place on the picture. */
    private static final int STRIDE = 5;
    /** What a box without depth is widened by, so a mask has something to measure against. */
    private static final double SLAB = 0.01D;

    private float[] points = new float[64 * STRIDE];
    private int[] colors = new int[64];
    private int[] lights = new int[64];
    private int size;
    /** Whether the next vertex starts something apart. */
    private boolean apart;

    /** What is added next is not joined to what there is. */
    public void cut()
    {
        this.apart = this.size > 0;
    }

    public void add(float x, float y, float z, float u, float v, int color, int light)
    {
        if (this.apart)
        {
            this.apart = false;

            /* Triangles with no area go from one to the other */
            int last = this.size - 1;

            this.put(this.x(last), this.y(last), this.z(last), this.u(last), this.v(last), this.color(last), this.light(last));
            this.put(x, y, z, u, v, color, light);
        }

        this.put(x, y, z, u, v, color, light);
    }

    private void put(float x, float y, float z, float u, float v, int color, int light)
    {
        if (this.size == this.colors.length)
        {
            this.points = Arrays.copyOf(this.points, this.points.length * 2);
            this.colors = Arrays.copyOf(this.colors, this.size * 2);
            this.lights = Arrays.copyOf(this.lights, this.size * 2);
        }

        int at = this.size * STRIDE;

        this.points[at] = x;
        this.points[at + 1] = y;
        this.points[at + 2] = z;
        this.points[at + 3] = u;
        this.points[at + 4] = v;
        this.colors[this.size] = color;
        this.lights[this.size] = light;
        this.size += 1;
    }

    /** Takes every point to another space. */
    public void transform(Matrix4f matrix)
    {
        Vector3f point = new Vector3f();

        for (int i = 0; i < this.size; i++)
        {
            matrix.transformPosition(point.set(this.x(i), this.y(i), this.z(i)));
            this.points[i * STRIDE] = point.x;
            this.points[i * STRIDE + 1] = point.y;
            this.points[i * STRIDE + 2] = point.z;
        }
    }

    public int size()
    {
        return this.size;
    }

    public float x(int vertex)
    {
        return this.points[vertex * STRIDE];
    }

    public float y(int vertex)
    {
        return this.points[vertex * STRIDE + 1];
    }

    public float z(int vertex)
    {
        return this.points[vertex * STRIDE + 2];
    }

    public float u(int vertex)
    {
        return this.points[vertex * STRIDE + 3];
    }

    public float v(int vertex)
    {
        return this.points[vertex * STRIDE + 4];
    }

    public int color(int vertex)
    {
        return this.colors[vertex];
    }

    public int light(int vertex)
    {
        return this.lights[vertex];
    }

    /** The box around the strip, which the masks of the colour effects are measured against. */
    public ColorBounds bounds()
    {
        double[] min = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE};
        double[] max = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};

        for (int i = 0; i < this.size; i++)
        {
            for (int axis = 0; axis < 3; axis++)
            {
                min[axis] = Math.min(min[axis], this.points[i * STRIDE + axis]);
                max[axis] = Math.max(max[axis], this.points[i * STRIDE + axis]);
            }
        }

        return new ColorBounds(min[0] - SLAB, min[1] - SLAB, min[2] - SLAB, max[0] + SLAB, max[1] + SLAB, max[2] + SLAB);
    }
}
