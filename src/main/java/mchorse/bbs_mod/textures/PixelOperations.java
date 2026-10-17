package mchorse.bbs_mod.textures;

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
