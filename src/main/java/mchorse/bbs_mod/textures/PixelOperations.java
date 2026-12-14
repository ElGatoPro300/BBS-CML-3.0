package mchorse.bbs_mod.textures;

import java.util.Random;

/** Pure pixel operations shared by painting, layers, resize and clipboard tools. */
public final class PixelOperations
{
    private PixelOperations()
    {}

    public static int blend(int destination, int source, float opacity, boolean erase, boolean alphaLock)
    {
        float da = (destination >>> 24) / 255F;
        float sa = (source >>> 24) / 255F * opacity;

        if (erase && alphaLock)
        {
            return destination;
        }

        if (erase)
        {
            return (destination & 0xffffff) | (Math.round(da * (1F - opacity) * 255F) << 24);
        }

        if (alphaLock && da == 0F)
        {
            return destination;
        }

        float alpha = sa + da * (1F - sa);

        if (alpha <= 0F)
        {
            return destination;
        }

        int result = Math.round((alphaLock ? da : alpha) * 255F) << 24;

        for (int shift = 0; shift <= 16; shift += 8)
        {
            float src = (source >>> shift) & 255;
            float dst = (destination >>> shift) & 255;
            int value = Math.round((src * sa + dst * da * (1F - sa)) / alpha);

            result |= Math.min(255, Math.max(0, value)) << shift;
        }

        return result;
    }

    /** Lightens a colour (dodge) or darkens it (burn) by a fraction of the way to white or to black; transparent pixels stay as they are. */
    public static int shade(int color, boolean burn, float amount)
    {
        if ((color >>> 24) == 0)
        {
            return color;
        }

        float delta = Math.max(0F, Math.min(1F, amount)) * 0.2F;
        int result = color & 0xff000000;

        for (int shift = 0; shift <= 16; shift += 8)
        {
            float channel = (color >>> shift) & 255;
            float value = burn ? channel * (1F - delta) : channel + (255F - channel) * delta;

            result |= Math.min(255, Math.max(0, Math.round(value))) << shift;
        }

        return result;
    }

    /** Moves the three colour channels together by a random amount, so that a flat area gets a grain; transparent pixels stay as they are. */
    public static int noise(int color, float amount, Random random)
    {
        if ((color >>> 24) == 0)
        {
            return color;
        }

        int offset = Math.round((random.nextFloat() - 0.5F) * 2F * Math.max(0F, Math.min(1F, amount)) * 0.25F * 255F);
        int result = color & 0xff000000;

        for (int shift = 0; shift <= 16; shift += 8)
        {
            result |= Math.min(255, Math.max(0, ((color >>> shift) & 255) + offset)) << shift;
        }

        return result;
    }

    /** Brightness moves every channel by up to a full range and contrast pulls them away from, or toward, the middle grey; both go from -1 to 1. */
    public static void adjust(int[] image, int width, PixelRegion region, float brightness, float contrast)
    {
        float scale = contrast >= 0F ? 1F + contrast * 3F : 1F + contrast;

        for (int y = region.y(); y < region.y() + region.height(); y++)
        {
            for (int x = region.x(); x < region.x() + region.width(); x++)
            {
                int color = image[x + y * width];
                int result = color & 0xff000000;

                /* What cannot be seen is left as it is, so that the file does not change where nothing shows */
                if (result == 0)
                {
                    continue;
                }

                for (int shift = 0; shift <= 16; shift += 8)
                {
                    float value = (((color >>> shift) & 255) - 127.5F) * scale + 127.5F + brightness * 255F;

                    result |= Math.min(255, Math.max(0, Math.round(value))) << shift;
                }

                image[x + y * width] = result;
            }
        }
    }

    /** One colour channel of a layer ({@code top}) over what is below it ({@code base}), for the blend modes 1 to 6: multiply, screen, overlay, add, darken and lighten. */
    public static int blendChannel(int mode, int top, int base)
    {
        return switch (mode)
        {
            case 1 -> top * base / 255;
            case 2 -> 255 - (255 - top) * (255 - base) / 255;
            case 3 -> base < 128 ? 2 * top * base / 255 : 255 - 2 * (255 - top) * (255 - base) / 255;
            case 4 -> Math.min(255, top + base);
            case 5 -> Math.min(top, base);
            default -> Math.max(top, base);
        };
    }

    public static int[] resize(int[] source, int sw, int sh, int width, int height, boolean scale, int anchorX, int anchorY)
    {
        int[] result = new int[Math.multiplyExact(width, height)];
        int offsetX = (width - sw) * anchorX / 2;
        int offsetY = (height - sh) * anchorY / 2;

        for (int y = 0; y < height; y++)
        {
            for (int x = 0; x < width; x++)
            {
                int sx = scale ? (int) ((long) x * sw / width) : x - offsetX;
                int sy = scale ? (int) ((long) y * sh / height) : y - offsetY;

                if (sx >= 0 && sy >= 0 && sx < sw && sy < sh)
                {
                    result[x + y * width] = source[sx + sy * sw];
                }
            }
        }

        return result;
    }

    public static int[] crop(int[] source, int width, PixelRegion region)
    {
        int[] result = new int[region.width() * region.height()];

        for (int y = 0; y < region.height(); y++)
        {
            System.arraycopy(source, region.x() + (region.y() + y) * width, result, y * region.width(), region.width());
        }

        return result;
    }

    public static void transform(int[] image, int width, PixelRegion region, int operation)
    {
        int[] source = crop(image, width, region);

        for (int y = 0; y < region.height(); y++)
        {
            for (int x = 0; x < region.width(); x++)
            {
                int sx = operation == 0 ? region.width() - x - 1 : x;
                int sy = operation == 1 ? region.height() - y - 1 : y;
                int color = source[sx + sy * region.width()];

                if (operation == 2)
                {
                    color ^= 0xffffff;
                }
                else if (operation == 3)
                {
                    int gray = Math.round(((color >>> 16) & 255) * 0.2126F
                        + ((color >>> 8) & 255) * 0.7152F + (color & 255) * 0.0722F);
                    color = (color & 0xff000000) | gray << 16 | gray << 8 | gray;
                }

                image[region.x() + x + (region.y() + y) * width] = color;
            }
        }
    }
}
