package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.motion.MotionHash;

import org.joml.Vector3f;

/**
 * Makes some parts of a smear shorter than others, so its end is ragged. The pattern is stuck to the limb and does not run over it. Zero-UI.
 *
 * @param amount how much shorter the shortest ones are, 0 to 1
 * @param size   how wide each part is on each axis of the limb, in blocks at rest
 */
public record SmearNoise(float amount, Vector3f size, int seed)
{
    public static final SmearNoise NONE = new SmearNoise(0F, new Vector3f(1F), 0);

    private static final float MIN_SIZE = 1.0E-3F;
    /** The place of an edge at rest is worked out from the pose: one that measures a whole number of parts would be cut in one more in some frames. */
    private static final float LOOSE = 1.001F;

    private static float mix(float a, float b, float part)
    {
        return a + (b - a) * part;
    }

    public SmearNoise
    {
        size = new Vector3f(size).max(new Vector3f(MIN_SIZE));
    }

    public boolean isNone()
    {
        return !(this.amount > 0F);
    }

    /** The same with parts that are not narrower than a size. */
    SmearNoise atLeast(float size)
    {
        return size > this.least() ? new SmearNoise(this.amount, new Vector3f(this.size).max(new Vector3f(size)), this.seed) : this;
    }

    /** @return the narrowest side of a part */
    float least()
    {
        return this.size.get(this.size.minComponent());
    }

    /** @return how far it is from one part to the next one along a direction, seen on the limb at rest */
    float along(Vector3f direction)
    {
        float least = this.least();
        float length = direction.length();
        float parts = new Vector3f(direction).div(this.size).length();

        return least == this.size.get(this.size.maxComponent()) || !(length > 0F) || !(parts > 0F) ? least : length / parts * LOOSE;
    }

    /** @return how much of its length a point keeps, 0 to 1, by its place on the limb at rest */
    public float keep(float x, float y, float z)
    {
        float atX = x / this.size.x;
        float atY = y / this.size.y;
        float atZ = z / this.size.z;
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
            mix(MotionHash.at(x, y, z, this.seed), MotionHash.at(x + 1, y, z, this.seed), partX),
            mix(MotionHash.at(x, y + 1, z, this.seed), MotionHash.at(x + 1, y + 1, z, this.seed), partX),
            partY
        );
    }

    void key(GeometryKey key)
    {
        key.add(this.amount).add(this.size.x).add(this.size.y).add(this.size.z).add(this.seed);
    }
}
