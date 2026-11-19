package mchorse.bbs_mod.forms.forms.utils.fluid;

/** Bounded, engine-independent inputs, including validation of untrusted persisted Values. */
public record FluidParameters(
    int mode,
    int quality,
    float width,
    float depth,
    float radius,
    float amplitude,
    float frequency,
    float speed,
    float turbulence,
    float damping,
    float tension,
    int seed
)
{
    public FluidParameters
    {
        mode = Math.max(0, Math.min(2, mode));
        quality = Math.max(0, Math.min(2, quality));
        width = finite(width, 10F, 0.05F, 1024F);
        depth = finite(depth, 10F, 0.05F, 1024F);
        radius = finite(radius, 1F, 0.025F, 64F);
        amplitude = finite(amplitude, 0.25F, 0F, 8F);
        frequency = finite(frequency, 1F, 0.01F, 16F);
        speed = finite(speed, 1F, 0F, 8F);
        turbulence = finite(turbulence, 0.1F, 0F, 1F);
        damping = finite(damping, 0.5F, 0F, 1F);
        tension = finite(tension, 0.5F, 0F, 1F);
    }

    public static float finite(float value, float fallback, float min, float max)
    {
        return Float.isFinite(value) ? Math.max(min, Math.min(max, value)) : fallback;
    }

    public int segments()
    {
        return 16 << this.quality;
    }
}
