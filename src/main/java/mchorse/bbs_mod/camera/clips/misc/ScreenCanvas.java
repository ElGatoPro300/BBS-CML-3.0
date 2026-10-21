package mchorse.bbs_mod.camera.clips.misc;

/** Contains the authored 16:9 frame in any output format using one uniform scale. */
public record ScreenCanvas(int width, int height)
{
    public static final int REFERENCE_WIDTH = 960;
    public static final int REFERENCE_HEIGHT = 540;

    public static ScreenCanvas forResolution(int width, int height)
    {
        if (width <= 0 || height <= 0)
        {
            return new ScreenCanvas(REFERENCE_WIDTH, REFERENCE_HEIGHT);
        }

        double scale = Math.min(width / (double) REFERENCE_WIDTH, height / (double) REFERENCE_HEIGHT);

        return new ScreenCanvas((int) Math.round(width / scale), (int) Math.round(height / scale));
    }

    public static float overlayWidth(float percent)
    {
        return REFERENCE_WIDTH * percent / 100F;
    }

    public static float overlayHeight(float percent)
    {
        return REFERENCE_HEIGHT * percent / 100F;
    }

    public static double widthPercent(double units)
    {
        return units * 100D / REFERENCE_WIDTH;
    }

    public static double heightPercent(double units)
    {
        return units * 100D / REFERENCE_HEIGHT;
    }
}
