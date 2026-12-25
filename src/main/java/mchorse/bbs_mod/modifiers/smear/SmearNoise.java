package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;

/**
 * Makes some parts of a smear shorter than others, so its end is ragged. The pattern is stuck to the limb and does not run over it. Zero-UI.
 *
 * @param amount how much shorter the shortest ones are, 0 to 1
 * @param size   how wide each part is, in blocks at rest
 */
public record SmearNoise(float amount, float size, int seed)
{
    public static final SmearNoise NONE = new SmearNoise(0F, 1F, 0);

    private static final float MIN_SIZE = 1.0E-3F;

    private static float hash(int x, int y, int z, int seed)
    {
        int hash = x * 0x1657F1ED ^ y * 0x27D4EB2F ^ z * 0x165667B1 ^ seed * 0x5F356495;

        hash = (hash ^ hash >>> 15) * 0x2C1B3C6D;
        hash = (hash ^ hash >>> 12) * 0x297A2D39;

        return ((hash ^ hash >>> 15) & 0xFFFF) / 65535F;
    }

    private static float mix(float a, float b, float part)
    {
        return a + (b - a) * part;
    }

    public SmearNoise
    {
        size = Math.max(size, MIN_SIZE);
    }

    public boolean isNone()
    {
        return !(this.amount > 0F);
    }

    /** The same with parts that are not narrower than a size. */
    SmearNoise atLeast(float size)
    {
        return size > this.size ? new SmearNoise(this.amount, size, this.seed) : this;
    }

    /** @return how much of its length a point keeps, 0 to 1, by its place on the limb at rest */
    public float keep(float x, float y, float z)
    {
        float atX = x / this.size;
        float atY = y / this.size;
        float atZ = z / this.size;
        int cellX = (int) Math.floor(atX);
        int cellY = (int) Math.floor(atY);
        int cellZ = (int) Math.floor(atZ);
        float partX = atX - cellX;
        float partY = atY - cellY;

        return 1F - this.amount * mix(this.layer(cellX, cellY, cellZ, partX, partY), this.layer(cellX, cellY, cellZ + 1, partX, partY), atZ - cellZ);
    }

    private float layer(int x, int y, int z, float partX, float partY)
    {
        return mix(
            mix(hash(x, y, z, this.seed), hash(x + 1, y, z, this.seed), partX),
            mix(hash(x, y + 1, z, this.seed), hash(x + 1, y + 1, z, this.seed), partX),
            partY
        );
    }

    void key(GeometryKey key)
    {
        key.add(this.amount).add(this.size).add(this.seed);
    }
}
