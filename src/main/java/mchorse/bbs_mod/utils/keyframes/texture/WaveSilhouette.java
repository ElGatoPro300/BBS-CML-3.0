package mchorse.bbs_mod.utils.keyframes.texture;

import java.util.function.IntBinaryOperator;

/**
 * The outer outline of an image seen from its center: how far it reaches in each direction, as a share of the longest of
 * them. Holes and the gaps between pieces are filled. A texel is part of the image by its luminance times its alpha, as in
 * the Texture shape of the color mask, so both what is transparent and what is black are left out.
 */
public final class WaveSilhouette
{
    private static final int DIRECTIONS = 1440;
    /* Low enough that a saturated blue still counts */
    private static final float MIN_COVERAGE = 0.05F;
    /* A direction with nothing, or next to nothing, would make the wave all but stop there */
    private static final float MIN_RADIUS = 0.2F;
    private static final float STEP = 0.5F;
    private static final float TURN = (float) (Math.PI * 2D);

    private final float[] radii;

    private WaveSilhouette(float[] radii)
    {
        this.radii = radii;
    }

    /**
     * @param rgba the texel at a column and a row, the top row first, as {@code 0xRRGGBBAA}
     * @return {@code null} when no texel of the image counts
     */
    public static WaveSilhouette of(int width, int height, IntBinaryOperator rgba)
    {
        float[] radii = new float[DIRECTIONS];
        float longest = 0F;
        float farthest = (float) Math.sqrt(width * width + height * height) / 2F;

        for (int i = 0; i < DIRECTIONS; i++)
        {
            float angle = TURN * i / DIRECTIONS;

            radii[i] = reachOf(width, height, rgba, (float) Math.cos(angle), (float) Math.sin(angle), farthest);
            longest = Math.max(longest, radii[i]);
        }

        if (longest <= 0F)
        {
            return null;
        }

        for (int i = 0; i < DIRECTIONS; i++)
        {
            radii[i] = Math.max(MIN_RADIUS, radii[i] / longest);
        }

        return new WaveSilhouette(radii);
    }

    /** How far from the center of the image the last texel that counts is, walking in from outside; 0 with none. */
    private static float reachOf(int width, int height, IntBinaryOperator rgba, float cos, float sin, float farthest)
    {
        for (float way = farthest; way > 0F; way -= STEP)
        {
            int x = (int) Math.floor(width / 2F + cos * way);
            /* Rows go down and angles go up */
            int y = (int) Math.floor(height / 2F - sin * way);

            if (x >= 0 && y >= 0 && x < width && y < height && covers(rgba.applyAsInt(x, y)))
            {
                return way;
            }
        }

        return 0F;
    }

    private static boolean covers(int rgba)
    {
        float red = (rgba >>> 24 & 0xFF) / 255F;
        float green = (rgba >>> 16 & 0xFF) / 255F;
        float blue = (rgba >>> 8 & 0xFF) / 255F;
        float alpha = (rgba & 0xFF) / 255F;

        return (0.2126F * red + 0.7152F * green + 0.0722F * blue) * alpha >= MIN_COVERAGE;
    }

    /** @param angle in radians, counterclockwise from the right of the image */
    public float radius(float angle)
    {
        float at = angle / TURN;

        at = (at - (float) Math.floor(at)) * DIRECTIONS;

        int index = (int) at % DIRECTIONS;
        float share = at - (int) at;

        return this.radii[index] + (this.radii[(index + 1) % DIRECTIONS] - this.radii[index]) * share;
    }

    /**
     * @param x to the right of the center
     * @param y up from it
     * @return how many times the outline has to grow to get to that point
     */
    public float gauge(float x, float y)
    {
        float way = (float) Math.sqrt(x * x + y * y);

        return way == 0F ? 0F : way / this.radius((float) Math.atan2(y, x));
    }
}
