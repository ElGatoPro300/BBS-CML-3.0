package mchorse.bbs_mod.forms.forms.utils.fluid;

/** A compact, finite-duration contact wave; evaluation never advances mutable simulation state. */
public record FluidRipple(float x, float z, float tick, float radius, float strength)
{
    public FluidRipple
    {
        x = FluidParameters.finite(x, 0F, -4096F, 4096F);
        z = FluidParameters.finite(z, 0F, -4096F, 4096F);
        tick = Float.isFinite(tick) ? tick : 0F;
        radius = FluidParameters.finite(radius, 0.4F, 0.05F, 4F);
        strength = FluidParameters.finite(strength, 0F, -1F, 1F);
    }

    public float height(float px, float pz, float at, float damping)
    {
        float age = (at - this.tick) / 20F;

        if (age < 0F || age >= 4F)
        {
            return 0F;
        }

        double distance = Math.hypot(px - this.x, pz - this.z);
        double ring = distance - age * 2D;

        if (Math.abs(ring) > this.radius * 4D)
        {
            return 0F;
        }

        double envelope = Math.exp(-ring * ring / (this.radius * this.radius * 2D));
        double fade = Math.pow(1D - age / 4D, 2D) * Math.exp(-age * (0.4D + damping * 2D));

        return (float) (this.strength * Math.cos(ring * 5D) * envelope * fade);
    }
}
