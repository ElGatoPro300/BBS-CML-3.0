package mchorse.bbs_mod.platform;

import com.mojang.blaze3d.platform.NativeImage;

/** The pixels of the images of the game. */
public final class NativeImages
{
    private NativeImages()
    {}

    public static int argb(NativeImage image, int x, int y)
    {
        return image.getPixel(x, y);
    }

    public static void argb(NativeImage image, int x, int y, int color)
    {
        image.setPixel(x, y, color);
    }
}
