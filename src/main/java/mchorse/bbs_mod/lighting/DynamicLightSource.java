package mchorse.bbs_mod.lighting;

/**
 * Immutable 3D dynamic light source in world coordinates.
 * Pure domain value type with zero engine dependencies.
 */
public final class DynamicLightSource
{
    public static final float MAX_LUMINANCE = 15F;
    public static final float MAX_RADIUS = 24F;
    public static final float DEFAULT_RADIUS_PER_LEVEL = 0.55F;

    private final double x;
    private final double y;
    private final double z;
    private final float luminance;
    private final float radius;
    private final float effectiveRadius;
    private final float effectiveRadiusSq;

    public static float computeEffectiveRadius(float luminance, float configuredRadius)
    {
        if (luminance <= 0F)
        {
            return 0F;
        }

        if (configuredRadius > 0F)
        {
            return Math.min(MAX_RADIUS, configuredRadius);
        }

        return Math.max(1F, luminance * DEFAULT_RADIUS_PER_LEVEL);
    }

    public DynamicLightSource(double x, double y, double z, float luminance, float radius)
    {
        this.x = x;
        this.y = y;
        this.z = z;
        this.luminance = Math.max(0F, Math.min(MAX_LUMINANCE, luminance));
        this.radius = Math.max(0F, Math.min(MAX_RADIUS, radius));
        this.effectiveRadius = computeEffectiveRadius(this.luminance, this.radius);
        this.effectiveRadiusSq = this.effectiveRadius * this.effectiveRadius;
    }

    public double getX()
    {
        return this.x;
    }

    public double getY()
    {
        return this.y;
    }

    public double getZ()
    {
        return this.z;
    }

    public float getLuminance()
    {
        return this.luminance;
    }

    public float getRadius()
    {
        return this.radius;
    }

    public float getEffectiveRadius()
    {
        return this.effectiveRadius;
    }

    public boolean isValid()
    {
        return this.luminance > 0F && this.effectiveRadius > 0F;
    }

    public float sampleAt(double px, double py, double pz)
    {
        double dx = px - this.x;
        double dy = py - this.y;
        double dz = pz - this.z;
        double distSq = dx * dx + dy * dy + dz * dz;

        if (distSq >= this.effectiveRadiusSq)
        {
            return 0F;
        }

        if (distSq <= 0.0001D)
        {
            return this.luminance;
        }

        float dist = (float) Math.sqrt(distSq);
        float falloff = 1F - (dist / this.effectiveRadius);

        return Math.max(0F, this.luminance * falloff);
    }

    public boolean isNear(DynamicLightSource other, double posEpsSq)
    {
        double dx = this.x - other.x;
        double dy = this.y - other.y;
        double dz = this.z - other.z;

        return dx * dx + dy * dy + dz * dz <= posEpsSq;
    }

    public boolean approximatelyEquals(DynamicLightSource other, double posEpsSq, float lumEps, float radiusEps)
    {
        return this.isNear(other, posEpsSq)
            && Math.abs(this.luminance - other.luminance) <= lumEps
            && Math.abs(this.effectiveRadius - other.effectiveRadius) <= radiusEps;
    }
}
