package mchorse.bbs_mod.camera.clips.effects;

import mchorse.bbs_mod.utils.MathUtils;

/**
 * Keeps the framing of a positive fisheye: its UV warp zooms into the frame to stay in
 * bounds, and a camera dolly along the look axis can counter that zoom so a subject
 * keeps a similar size on screen. The dolly is scaled by the animatable distance factor.
 */
public final class LensFraming
{
    /** {@code r²} at the corners of the unit square (offset ±0.5, ±0.5). */
    private static final float CORNER_R2 = 0.5F;
    /** UV half-diagonal of the unit square. */
    private static final float CORNER_RADIUS = 0.70710678F;
    /** Reference subject distance (blocks) used to turn the fit zoom into a dolly. */
    private static final float FOCUS_BLOCKS = 4F;

    private LensFraming()
    {}

    /** The same UV fit scale the fisheye shader uses for a positive distortion; above 1 the warp zooms in. */
    public static float positiveFitScale(float distortion, float radiusX, float radiusY, float hardness)
    {
        if (distortion <= 1.0e-6F)
        {
            return 1F;
        }

        float rx = Math.max(radiusX * CORNER_RADIUS, 1.0e-6F);
        float ry = Math.max(radiusY * CORNER_RADIUS, 1.0e-6F);
        float feather = (1F - MathUtils.clamp(hardness, 0F, 1F)) * 0.75F;
        /* Isotropic extent capped at the UV half-edge, as in the shader */
        float extent = Math.min(0.5F, Math.max(rx, ry) * (1F + feather));

        return Math.max(1F, extent * (1F + distortion * CORNER_R2) / 0.5F);
    }

    /** Look-axis distance that counters the fit zoom, before the distance factor: negative dollies back. */
    public static float distanceOffset(float distortion, float radiusX, float radiusY, float hardness)
    {
        float fit = positiveFitScale(distortion, radiusX, radiusY, hardness);

        return fit <= 1.0e-4F ? 0F : FOCUS_BLOCKS * (1F - fit);
    }
}
