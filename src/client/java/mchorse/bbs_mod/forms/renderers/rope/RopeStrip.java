package mchorse.bbs_mod.forms.renderers.rope;

import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;

import java.util.Arrays;

/**
 * The vertices of a rope or a bobber as a strip of triangles, in the space its points are given in. Each
 * triangle takes the color of the vertex that closes it, as the program of the lead of the game does.
 */
final class RopeStrip
{
    /** The numbers of a vertex: its place and its place on the picture. */
    private static final int STRIDE = 5;
    /** What a box without depth is widened by, so a mask has something to measure against. */
    private static final double SLAB = 0.01D;

    private float[] points = new float[64 * STRIDE];
    private int[] colors = new int[64];
    private int[] lights = new int[64];
    private int size;

    void add(float x, float y, float z, float u, float v, int color, int light)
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

    int size()
    {
        return this.size;
    }

    float x(int vertex)
    {
        return this.points[vertex * STRIDE];
    }

    float y(int vertex)
    {
        return this.points[vertex * STRIDE + 1];
    }

    float z(int vertex)
    {
        return this.points[vertex * STRIDE + 2];
    }

    float u(int vertex)
    {
        return this.points[vertex * STRIDE + 3];
    }

    float v(int vertex)
    {
        return this.points[vertex * STRIDE + 4];
    }

    int color(int vertex)
    {
        return this.colors[vertex];
    }

    int light(int vertex)
    {
        return this.lights[vertex];
    }

    /** The box around the strip, which the masks of the colour effects are measured against. */
    ColorBounds bounds()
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
