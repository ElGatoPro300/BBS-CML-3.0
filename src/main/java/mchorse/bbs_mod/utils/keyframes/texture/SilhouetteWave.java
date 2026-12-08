package mchorse.bbs_mod.utils.keyframes.texture;

/**
 * A wave that grows as the outline of an image: the outline, how it is turned and stretched, and what it does in depth.
 *
 * <p>Unlike the distances of {@link TextureWaveShape}, this one is not convex: the farthest point of a face may be inside it,
 * not at a corner.
 *
 * @param rotation in degrees, counterclockwise as seen from the front
 * @param width    how much the image is stretched sideways, before it is turned; only its share of {@code height} shows, since
 *                 the wave grows until it has covered everything
 */
public record SilhouetteWave(WaveSilhouette outline, float rotation, float width, float height, WaveDepth depth)
{
    public static final float MIN_STRETCH = 0.01F;

    public SilhouetteWave
    {
        width = Math.max(MIN_STRETCH, width);
        height = Math.max(MIN_STRETCH, height);
        depth = depth == null ? WaveDepth.PRISM : depth;
    }

    /** The same offsets and ratios as {@link TextureWaveShape#distance}, in heights of the box. */
    public float distance(float dx, float dy, float dz, float widthRatio, float depthRatio)
    {
        float x = dx * widthRatio;
        float z = dz * depthRatio;

        return switch (this.depth)
        {
            case PRISM -> Math.max(this.flat(x, dy), Math.abs(z));
            case PROJECTION -> this.flat(x, dy);
            case REVOLVE -> this.flat((float) Math.sqrt(x * x + z * z), dy);
        };
    }

    private float flat(float x, float y)
    {
        double angle = Math.toRadians(this.rotation);
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);

        return this.outline.gauge((x * cos + y * sin) / this.width, (y * cos - x * sin) / this.height);
    }
}
