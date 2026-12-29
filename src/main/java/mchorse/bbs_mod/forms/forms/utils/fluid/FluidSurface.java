package mchorse.bbs_mod.forms.forms.utils.fluid;

import mchorse.bbs_mod.modifiers.geometry.mesh.GeometrySheet;

import java.util.List;

/** Reusable indexed geometry; positions and normals are evaluated once per unique grid vertex. */
public final class FluidSurface
{
    private int segments;
    private boolean sphere;
    private float[] positions = new float[0];
    private float[] normals = new float[0];
    private float[] uv = new float[0];
    private int[] indices = new int[0];

    public static float height(
        FluidParameters parameters,
        float x,
        float z,
        float tick,
        List<FluidRipple> ripples,
        FluidHeightField live
    )
    {
        float at = Float.isFinite(tick) ? tick : 0F;
        float height = wave(parameters, x, z, at / 20D * parameters.speed());

        if (live != null)
        {
            height += live.sample(x / parameters.width() + 0.5F, z / parameters.depth() + 0.5F);
        }

        for (int i = 0; i < Math.min(128, ripples.size()); i++)
        {
            height += ripples.get(i).height(x, z, at, parameters.damping());
        }

        return Math.max(-8F, Math.min(8F, height));
    }

    private static float wave(FluidParameters p, float x, float z, double time)
    {
        double phase = (p.seed() * 0.61803398875D) % (Math.PI * 2D);
        double f = p.frequency();
        double height = Math.sin(x * f + time + phase) * 0.6D
            + Math.sin(z * f * 0.73D - time * 1.3D + phase) * 0.4D;

        if (p.mode() == 0)
        {
            height *= 0.25D;
        }

        height += Math.sin((x + z) * f * 2.3D + time * 2D + phase) * p.turbulence() * 0.3D;

        return (float) height * p.amplitude();
    }

    public void evaluate(FluidParameters parameters, float tick, List<FluidRipple> ripples)
    {
        this.evaluate(parameters, tick, ripples, null);
    }

    public void evaluate(FluidParameters parameters, float tick, List<FluidRipple> ripples, FluidHeightField live)
    {
        this.configure(parameters.segments(), parameters.mode() == 2);
        double time = (Float.isFinite(tick) ? tick : 0F) / 20D * parameters.speed();
        int stride = this.segments + 1;

        for (int z = 0; z <= this.segments; z++)
        {
            for (int x = 0; x <= this.segments; x++)
            {
                int vertex = x + z * stride;
                float u = x / (float) this.segments;
                float v = z / (float) this.segments;

                this.uv[vertex * 2] = u;
                this.uv[vertex * 2 + 1] = v;

                if (this.sphere)
                {
                    double latitude = v * Math.PI;
                    double longitude = u * Math.PI * 2D;
                    double wobble = Math.sin(latitude * 3D + time * 2D) * Math.cos(longitude * 2D)
                        * Math.sin(latitude) * (1D - parameters.tension()) * 0.15D
                        * Math.exp(-parameters.damping());
                    float radius = parameters.radius() * (1F + (float) wobble);

                    this.set(vertex,
                        (float) (Math.sin(latitude) * Math.cos(longitude)) * radius,
                        (float) Math.cos(latitude) * radius,
                        (float) (Math.sin(latitude) * Math.sin(longitude)) * radius);
                }
                else
                {
                    float px = (u - 0.5F) * parameters.width();
                    float pz = (v - 0.5F) * parameters.depth();

                    this.set(vertex, px, height(parameters, px, pz, tick, ripples, live), pz);
                }
            }
        }

        this.calculateNormals();
    }

    public void copyFrom(FluidSurface source)
    {
        if (this.positions.length != source.positions.length)
        {
            this.positions = new float[source.positions.length];
            this.normals = new float[source.normals.length];
        }

        System.arraycopy(source.positions, 0, this.positions, 0, this.positions.length);
        System.arraycopy(source.normals, 0, this.normals, 0, this.normals.length);
        this.uv = source.uv;
        this.indices = source.indices;
        this.sphere = source.sphere;
    }

    private void configure(int segments, boolean sphere)
    {
        if (this.segments == segments && this.sphere == sphere)
        {
            return;
        }

        this.segments = segments;
        this.sphere = sphere;
        int count = (segments + 1) * (segments + 1);
        this.positions = new float[count * 3];
        this.normals = new float[count * 3];
        this.uv = new float[count * 2];
        this.indices = new int[segments * (sphere ? segments - 1 : segments) * 6];
        int cursor = 0;

        for (int z = 0; z < segments; z++)
        {
            for (int x = 0; x < segments; x++)
            {
                int a = z * (segments + 1) + x;
                int b = a + 1;
                int c = a + segments + 1;
                int d = c + 1;

                if (!sphere || z > 0)
                {
                    this.indices[cursor++] = a;
                    this.indices[cursor++] = c;
                    this.indices[cursor++] = b;
                }

                if (!sphere || z < segments - 1)
                {
                    this.indices[cursor++] = b;
                    this.indices[cursor++] = c;
                    this.indices[cursor++] = d;
                }
            }
        }

        if (sphere)
        {
            for (int i = 0; i < this.indices.length; i += 3)
            {
                int swap = this.indices[i];
                this.indices[i] = this.indices[i + 1];
                this.indices[i + 1] = swap;
            }
        }
    }

    private void set(int vertex, float x, float y, float z)
    {
        this.positions[vertex * 3] = x;
        this.positions[vertex * 3 + 1] = y;
        this.positions[vertex * 3 + 2] = z;
    }

    private void calculateNormals()
    {
        int stride = this.segments + 1;

        for (int z = 0; z <= this.segments; z++)
        {
            for (int x = 0; x <= this.segments; x++)
            {
                int i = (z * stride + x) * 3;
                int left = (z * stride + Math.max(0, x - 1)) * 3;
                int right = (z * stride + Math.min(this.segments, x + 1)) * 3;

                if (this.sphere && (x == 0 || x == this.segments))
                {
                    left = (z * stride + this.segments - 1) * 3;
                    right = (z * stride + 1) * 3;
                }

                int down = (Math.max(0, z - 1) * stride + x) * 3;
                int up = (Math.min(this.segments, z + 1) * stride + x) * 3;
                float ax = this.positions[right] - this.positions[left];
                float ay = this.positions[right + 1] - this.positions[left + 1];
                float az = this.positions[right + 2] - this.positions[left + 2];
                float bx = this.positions[up] - this.positions[down];
                float by = this.positions[up + 1] - this.positions[down + 1];
                float bz = this.positions[up + 2] - this.positions[down + 2];
                float nx = by * az - bz * ay;
                float ny = bz * ax - bx * az;
                float nz = bx * ay - by * ax;

                if (this.sphere)
                {
                    nx = -nx;
                    ny = -ny;
                    nz = -nz;

                    if (z == 0 || z == this.segments)
                    {
                        nx = 0F;
                        ny = z == 0 ? 1F : -1F;
                        nz = 0F;
                    }
                }

                float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                this.normals[i] = nx / Math.max(0.000000000001F, length);
                this.normals[i + 1] = ny / Math.max(0.000000000001F, length);
                this.normals[i + 2] = nz / Math.max(0.000000000001F, length);
            }
        }
    }

    /** @return the surface over its UV, for something that moves its points. It has the ones of this one, so it lasts until the next {@link #evaluate} */
    public GeometrySheet sheet()
    {
        float[] lines = this.lines();

        return new GeometrySheet(lines, lines, this.positions, this.normals);
    }

    /** Where the points are along each side. */
    private float[] lines()
    {
        float[] lines = new float[this.uv.length == 0 ? 0 : (int) Math.round(Math.sqrt(this.uv.length / 2D))];

        for (int i = 0; i < lines.length; i++)
        {
            lines[i] = this.uv[i * 2];
        }

        return lines;
    }

    /** @return the same with no waves, for a pattern that stays as it is while the surface moves */
    public GeometrySheet stillSheet()
    {
        float[] lines = this.lines();
        float[] still = this.positions.clone();
        float[] facing = this.normals.clone();
        /* Nothing moves its poles */
        float radius = this.sphere ? this.positions[1] : 0F;

        for (int i = 0; i < still.length; i += 3)
        {
            float length = this.sphere ? (float) Math.sqrt(still[i] * still[i] + still[i + 1] * still[i + 1] + still[i + 2] * still[i + 2]) : 0F;

            still[i + 1] = this.sphere ? still[i + 1] : 0F;

            for (int axis = i; axis < i + 3; axis++)
            {
                facing[axis] = this.sphere ? still[axis] / Math.max(length, Float.MIN_NORMAL) : axis == i + 1 ? 1F : 0F;
                still[axis] = this.sphere ? facing[axis] * radius : still[axis];
            }
        }

        return new GeometrySheet(lines, lines, still, facing);
    }

    public float[] positions()
    {
        return this.positions;
    }

    public float[] normals()
    {
        return this.normals;
    }

    public float[] uv()
    {
        return this.uv;
    }

    public int[] indices()
    {
        return this.indices;
    }
}
