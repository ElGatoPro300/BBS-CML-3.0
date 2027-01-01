package mchorse.bbs_mod.platform;

import com.mojang.blaze3d.platform.NativeImage;

/** The pixels of the images of the game. */
public final class NativeImages
{
    private NativeImages()
    {}

    public static int argb(NativeImage image, int x, int y)
    {
        return swap(image.getPixelRGBA(x, y));
    }

    public static void argb(NativeImage image, int x, int y, int color)
    {
        image.setPixelRGBA(x, y, swap(color));
    }

    /** The game gives them as ABGR, as the bytes are in memory. */
    private static int swap(int color)
    {
        return color & 0xFF00FF00 | (color & 0xFF) << 16 | color >> 16 & 0xFF;
    }
}
