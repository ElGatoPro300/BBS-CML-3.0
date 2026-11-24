package mchorse.bbs_mod.forms.forms.utils;

import mchorse.bbs_mod.utils.MathUtils;

/**
 * The maths of the view of a framebuffer form (pure, no graphics): how many pixels its buffer has and how big its quad is for the
 * resolution, the scale and the view extents. One place, so the renderer, the gizmo matrices and the editor agree.
 *
 * <p>The extents multiply the canvas: with 1 the view is the plain crop, with a larger value more of the canvas shows while the content keeps
 * its world size. The pixels of the buffer grow with the extent up to {@link #MAX_EDGE}; past that the picture pixelates and the area keeps
 * growing, instead of allocating a huge buffer.</p>
 */
public final class FramebufferView
{
    public static final int MIN_EDGE = 2;
    public static final int MAX_EDGE = 4096;
    public static final float MIN_EXTENT = 0.01F;

    private FramebufferView()
    {}

    /** @return the extent kept away from zero (and from NaN), so the projection of the buffer stays invertible */
    public static float extent(float extent)
    {
        return extent >= MIN_EXTENT ? extent : MIN_EXTENT;
    }

    /** @return the resolution kept inside the limits of a buffer */
    public static int resolution(int value)
    {
        return MathUtils.clamp(value, MIN_EDGE, MAX_EDGE);
    }

    /** @return the pixels along one edge of the buffer: the resolution times the extent, within the limits */
    public static int edge(int resolution, float extent)
    {
        return MathUtils.clamp(Math.round(resolution(resolution) * extent(extent)), MIN_EDGE, MAX_EDGE);
    }

    /** @return the world size of one unit of the buffer along X: the scale, narrowed when the buffer is taller than wide */
    public static float unitX(int width, int height, float scale)
    {
        int w = resolution(width);
        int h = resolution(height);

        return scale * (h > w ? w / (float) h : 1F);
    }

    /** @return the world size of one unit of the buffer along Y: the scale, narrowed when the buffer is wider than tall */
    public static float unitY(int width, int height, float scale)
    {
        int w = resolution(width);
        int h = resolution(height);

        return scale * (w > h ? h / (float) w : 1F);
    }
}
