package mchorse.bbs_mod.utils.window;

/**
 * Physical framebuffer and logical UI dimensions, independent of native window APIs.
 */
public record WindowViewport(int pixelWidth, int pixelHeight, int width, int height, double scale)
{
    public static WindowViewport of(int pixelWidth, int pixelHeight, double scale)
    {
        int w = Math.max(1, pixelWidth);
        int h = Math.max(1, pixelHeight);
        double normalizedScale = Double.isFinite(scale) ? Math.max(1D, scale) : 1D;

        return new WindowViewport(w, h, Math.max(1, (int) Math.ceil(w / normalizedScale)),
            Math.max(1, (int) Math.ceil(h / normalizedScale)), normalizedScale);
    }

    public int cursorX(double x, int nativeWidth)
    {
        return (int) Math.floor(x * this.pixelWidth / Math.max(1, nativeWidth) / this.scale);
    }

    public int cursorY(double y, int nativeHeight)
    {
        return (int) Math.floor(y * this.pixelHeight / Math.max(1, nativeHeight) / this.scale);
    }
}
