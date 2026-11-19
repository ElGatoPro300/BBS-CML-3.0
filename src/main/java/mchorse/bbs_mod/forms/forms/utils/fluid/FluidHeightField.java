package mchorse.bbs_mod.forms.forms.utils.fluid;

import java.util.Arrays;

/** Bounded fixed-step surface waves. Only the client tick advances these buffers. */
public final class FluidHeightField
{
    private final int size;
    private float[] current;
    private float[] previous;
    private float[] next;
    private long revision;
    private boolean active;

    public FluidHeightField(int segments)
    {
        this.size = Math.max(17, Math.min(65, segments + 1));
        this.current = new float[this.size * this.size];
        this.previous = new float[this.current.length];
        this.next = new float[this.current.length];
    }

    public void impulse(float u, float v, float radiusU, float radiusV, float strength)
    {
        if (!Float.isFinite(u) || !Float.isFinite(v) || !Float.isFinite(strength) || Math.abs(strength) < 0.0001F)
        {
            return;
        }

        float x = u * (this.size - 1);
        float z = v * (this.size - 1);
        float rx = Math.max(0.8F, FluidParameters.finite(radiusU, 0.05F, 0F, 1F) * (this.size - 1));
        float rz = Math.max(0.8F, FluidParameters.finite(radiusV, 0.05F, 0F, 1F) * (this.size - 1));
        strength = FluidParameters.finite(strength, 0F, -1F, 1F);

        for (int j = Math.max(1, (int) (z - rz * 2F)); j <= Math.min(this.size - 2, (int) (z + rz * 2F)); j++)
        {
            for (int i = Math.max(1, (int) (x - rx * 2F)); i <= Math.min(this.size - 2, (int) (x + rx * 2F)); i++)
            {
                float dx = (i - x) / rx;
                float dz = (j - z) / rz;

                this.current[i + j * this.size] = Math.max(-4F, Math.min(4F,
                    this.current[i + j * this.size] + strength * (float) Math.exp(-(dx * dx + dz * dz) * 2D)));
            }
        }

        this.active = true;
        this.revision++;
    }

    public void step(float damping)
    {
        if (!this.active)
        {
            return;
        }

        float attenuation = 0.995F - FluidParameters.finite(damping, 0.5F, 0F, 1F) * 0.045F;
        float energy = 0F;

        for (int z = 1; z < this.size - 1; z++)
        {
            for (int x = 1; x < this.size - 1; x++)
            {
                int i = x + z * this.size;
                float center = this.current[i];
                float laplacian = this.current[i - 1] + this.current[i + 1]
                    + this.current[i - this.size] + this.current[i + this.size] - 4F * center;

                this.next[i] = Math.max(-4F, Math.min(4F, (2F * center - this.previous[i] + 0.24F * laplacian) * attenuation));
                energy = Math.max(energy, Math.abs(this.next[i]) + Math.abs(this.next[i] - center));
            }
        }

        float[] swap = this.previous;
        this.previous = this.current;
        this.current = this.next;
        this.next = swap;
        this.revision++;

        if (energy < 0.00005F)
        {
            this.clear();
        }
    }

    public float sample(float u, float v)
    {
        if (!Float.isFinite(u) || !Float.isFinite(v))
        {
            return 0F;
        }

        float x = Math.max(0F, Math.min(1F, u)) * (this.size - 1);
        float z = Math.max(0F, Math.min(1F, v)) * (this.size - 1);
        int x0 = (int) x;
        int z0 = (int) z;
        int x1 = Math.min(this.size - 1, x0 + 1);
        int z1 = Math.min(this.size - 1, z0 + 1);
        float top = this.current[x0 + z0 * this.size] * (1F - x + x0) + this.current[x1 + z0 * this.size] * (x - x0);
        float bottom = this.current[x0 + z1 * this.size] * (1F - x + x0) + this.current[x1 + z1 * this.size] * (x - x0);

        return top * (1F - z + z0) + bottom * (z - z0);
    }

    public void clear()
    {
        if (!this.active)
        {
            return;
        }

        Arrays.fill(this.current, 0F);
        Arrays.fill(this.previous, 0F);
        Arrays.fill(this.next, 0F);
        this.active = false;
        this.revision++;
    }

    public long revision()
    {
        return this.revision;
    }

    public int size()
    {
        return this.size;
    }
}
