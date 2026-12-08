package mchorse.bbs_mod.utils.keyframes.texture;

import java.util.Arrays;

/**
 * The moment the wave of a dissipation reaches each texel of an image of one size, kept from step to step: it only depends on the
 * surface, the origin, the blocks and the images, and finding it (a distance and a noise) is the costly part. It stands for the
 * surface it was made over, so it goes wherever the coordinates go. One instance serves one set of those inputs.
 */
public final class DissipationActivations implements TextureCoordinates
{
    private final TextureCoordinates surface;
    private final int width;
    private final int height;
    private final float reach;
    private final float widthRatio;
    private final float depthRatio;
    private final float[] activations;

    /**
     * @param surface the coordinates of the model, or {@code null} for the plane of the image
     * @param reach   the distance the wave covers, or {@code 0} for the diagonal of the box
     * @param widthRatio the width of the box the coordinates are in over its height
     * @param depthRatio its depth over its height
     */
    public DissipationActivations(TextureCoordinates surface, int width, int height, float reach, float widthRatio, float depthRatio)
    {
        this.surface = surface;
        this.reach = reach;
        this.widthRatio = widthRatio;
        this.depthRatio = depthRatio;
        this.width = width;
        this.height = height;
        this.activations = new float[width * height];

        Arrays.fill(this.activations, Float.NaN);
    }

    /** @return the kept activation of a texel, or NaN when it has not been found yet */
    float get(int x, int y)
    {
        return this.activations[y * this.width + x];
    }

    void keep(int x, int y, float activation)
    {
        this.activations[y * this.width + x] = activation;
    }

    float reach()
    {
        return this.reach;
    }

    float widthRatio()
    {
        return this.widthRatio;
    }

    float depthRatio()
    {
        return this.depthRatio;
    }

    @Override
    public int width()
    {
        return this.width;
    }

    @Override
    public int height()
    {
        return this.height;
    }

    @Override
    public float u(int pixelX, int pixelY)
    {
        return this.surface == null ? 0F : this.surface.u(pixelX, pixelY);
    }

    @Override
    public float v(int pixelX, int pixelY)
    {
        return this.surface == null ? 0F : this.surface.v(pixelX, pixelY);
    }

    @Override
    public float z(int pixelX, int pixelY)
    {
        return this.surface == null ? 0F : this.surface.z(pixelX, pixelY);
    }

    @Override
    public boolean isMapped(int pixelX, int pixelY)
    {
        return this.surface != null && this.surface.isMapped(pixelX, pixelY);
    }
}
