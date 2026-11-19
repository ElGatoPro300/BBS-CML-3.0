package mchorse.bbs_mod.forms.forms.utils.fluid;

/** Swept body contact catches a fast item even if neither end point lies on the surface. */
public record FluidImpact(float x, float z, float radius, float strength)
{
    public static FluidImpact intersect(
        float previousX,
        float previousY,
        float previousZ,
        float x,
        float y,
        float z,
        float halfWidth,
        float halfHeight,
        float halfDepth,
        float surfaceHeight,
        FluidParameters parameters,
        float sensitivity
    )
    {
        float dx = x - previousX;
        float dy = y - previousY;
        float dz = z - previousZ;
        float movement = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

        if (!Float.isFinite(movement) || movement < 0.002F
            || Math.min(previousY, y) - halfHeight > surfaceHeight + 0.04F
            || Math.max(previousY, y) + halfHeight < surfaceHeight - 0.04F)
        {
            return null;
        }

        float fraction = Math.abs(dy) < 0.00001F ? 1F : Math.max(0F, Math.min(1F, (surfaceHeight - previousY) / dy));
        float hitX = previousX + dx * fraction;
        float hitZ = previousZ + dz * fraction;

        if (Math.abs(hitX) > parameters.width() * 0.5F + halfWidth
            || Math.abs(hitZ) > parameters.depth() * 0.5F + halfDepth)
        {
            return null;
        }

        float radius = Math.max(0.15F, Math.min(2F, Math.max(halfWidth, halfDepth)));
        float force = Math.min(0.7F, movement * (Math.abs(dy) > 0.03F ? 2.5F : 1.5F))
            * FluidParameters.finite(sensitivity, 0.5F, 0F, 2F);

        return force <= 0F ? null : new FluidImpact(hitX, hitZ, radius, Math.min(1F, force));
    }
}
