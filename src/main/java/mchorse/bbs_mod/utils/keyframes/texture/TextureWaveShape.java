package mchorse.bbs_mod.utils.keyframes.texture;

/**
 * How the wave of a dissipation measures the way from its origin to a texel. The offsets come in the box the origin is given in,
 * where every axis goes from 0 to 1 whatever its length, so the shapes that look the same to every side first take the
 * offsets to a common unit: the height of the box.
 */
public enum TextureWaveShape
{
    /** The same distance to every side, as a ball. */
    SPHERE
    {
        @Override
        public float distance(float dx, float dy, float dz, float widthRatio, float depthRatio)
        {
            return length(dx * widthRatio, dy, dz * depthRatio);
        }
    },
    /** Stretched as the box is: the offsets are taken as they come. */
    ELLIPSE
    {
        @Override
        public float distance(float dx, float dy, float dz, float widthRatio, float depthRatio)
        {
            return length(dx, dy, dz);
        }
    },
    /** A cube with its sides along the axes of the box. */
    SQUARE
    {
        @Override
        public float distance(float dx, float dy, float dz, float widthRatio, float depthRatio)
        {
            return Math.max(Math.abs(dy), Math.max(Math.abs(dx * widthRatio), Math.abs(dz * depthRatio)));
        }
    },
    /**
     * The outline of an image, which a {@link SilhouetteWave} measures; this distance is the one of the sphere, for when there
     * is no image to read.
     */
    TEXTURE
    {
        @Override
        public float distance(float dx, float dy, float dz, float widthRatio, float depthRatio)
        {
            return SPHERE.distance(dx, dy, dz, widthRatio, depthRatio);
        }
    };

    /**
     * @param dx         the offset from the origin, in shares of the width of the box
     * @param dy         the same, of its height
     * @param dz         the same, of its depth; 0 on the plane of an image
     * @param widthRatio the width of the box over its height, negative when the box is seen mirrored from the front
     * @param depthRatio the depth of the box over its height
     * @return how far the wave has to go to get there: in heights of the box, or in the shares of the box for {@link #ELLIPSE}
     */
    public abstract float distance(float dx, float dy, float dz, float widthRatio, float depthRatio);

    /** @return the shape stored with that index, or {@link #SPHERE} for one out of range */
    public static TextureWaveShape fromIndex(int index)
    {
        TextureWaveShape[] shapes = values();

        return index >= 0 && index < shapes.length ? shapes[index] : SPHERE;
    }

    private static float length(float x, float y, float z)
    {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }
}
