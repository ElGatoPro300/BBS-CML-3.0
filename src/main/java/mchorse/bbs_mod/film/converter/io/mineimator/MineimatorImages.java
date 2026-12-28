package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPattern;

import java.awt.image.BufferedImage;

/** What Mine-imator does to a picture before a model of Minecraft wears it. */
final class MineimatorImages
{
    /** The side of a skin whose blocks are the ones of {@link #LIMBS}. */
    private static final int SKIN = 64;
    /** Where the right limbs of an old skin are (X, Y, width, height) and where the left ones go, turned around (X, Y). */
    private static final int[][] LIMBS = {
        {0, 20, 4, 12, 24, 52}, {4, 20, 4, 12, 20, 52}, {8, 20, 4, 12, 16, 52}, {12, 20, 4, 12, 28, 52},
        {4, 16, 4, 4, 20, 48}, {8, 16, 4, 4, 24, 48},
        {40, 20, 4, 12, 40, 52}, {44, 20, 4, 12, 36, 52}, {48, 20, 4, 12, 32, 52}, {52, 20, 4, 12, 44, 52},
        {44, 16, 4, 4, 36, 48}, {48, 16, 4, 4, 40, 48}
    };

    private MineimatorImages()
    {}

    static BufferedImage copy(BufferedImage image, int width, int height)
    {
        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);

        for (int y = 0; y < Math.min(height, image.getHeight()); y++)
        {
            for (int x = 0; x < Math.min(width, image.getWidth()); x++)
            {
                result.setRGB(x, y, image.getRGB(x, y));
            }
        }

        return result;
    }

    /** A white picture as big as another one. */
    /** The picture of a light where the pattern places it, black where there is none. */
    static BufferedImage place(BufferedImage image, MineimatorPattern.Baked pattern, int side)
    {
        BufferedImage result = new BufferedImage(side, side, BufferedImage.TYPE_INT_RGB);

        for (int y = 0; y < side; y++)
        {
            double v = pattern.getY((y + 0.5D) / side);

            for (int x = 0; x < side; x++)
            {
                double u = pattern.getX((x + 0.5D) / side);

                if (u >= 0D && v >= 0D)
                {
                    result.setRGB(x, y, image.getRGB((int) (u * image.getWidth()), (int) (v * image.getHeight())));
                }
            }
        }

        return result;
    }

    static BufferedImage createWhite(BufferedImage like)
    {
        BufferedImage result = new BufferedImage(like.getWidth(), like.getHeight(), BufferedImage.TYPE_INT_ARGB);

        for (int y = 0; y < result.getHeight(); y++)
        {
            for (int x = 0; x < result.getWidth(); x++)
            {
                result.setRGB(x, y, 0xFFFFFFFF);
            }
        }

        return result;
    }

    /** A material of SEUS (smooth, metal and light) as one of LabPBR. */
    static BufferedImage toLab(BufferedImage image)
    {
        BufferedImage result = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);

        for (int y = 0; y < result.getHeight(); y++)
        {
            for (int x = 0; x < result.getWidth(); x++)
            {
                int color = image.getRGB(x, y);
                int smooth = (int) Math.round((1D - Math.sqrt(1D - (color >> 16 & 0xFF) / 255D)) * 255D);
                int metal = (color >> 8 & 0xFF) > 127 ? 0xFF : 0;
                int light = (color & 0xFF) * 254 / 255;

                /* No light at all is written as the most of it */
                result.setRGB(x, y, (light == 0 ? 0xFF : light) << 24 | smooth << 16 | metal << 8);
            }
        }

        return result;
    }

    /** The same picture at the top left of a square. */
    static BufferedImage square(BufferedImage image)
    {
        int side = Math.max(image.getWidth(), image.getHeight());

        return image.getWidth() == image.getHeight() ? image : copy(image, side, side);
    }

    /** A skin of a person with both layers: the old ones have only one arm and one leg. */
    static BufferedImage createSkin(BufferedImage image)
    {
        int scale = Math.max(image.getWidth(), image.getHeight()) / SKIN;

        if (scale == 0 || image.getWidth() == image.getHeight() && !isEmpty(image, image.getHeight() / 2))
        {
            return square(image);
        }

        BufferedImage skin = copy(image, scale * SKIN, scale * SKIN);

        for (int[] limb : LIMBS)
        {
            int width = limb[2] * scale;

            for (int y = 0; y < limb[3] * scale; y++)
            {
                for (int x = 0; x < width; x++)
                {
                    skin.setRGB(limb[4] * scale + width - 1 - x, limb[5] * scale + y, skin.getRGB(limb[0] * scale + x, limb[1] * scale + y));
                }
            }
        }

        return skin;
    }

    private static boolean isEmpty(BufferedImage image, int top)
    {
        for (int y = top; y < image.getHeight(); y++)
        {
            for (int x = 0; x < image.getWidth(); x++)
            {
                if (image.getRGB(x, y) >>> 24 != 0)
                {
                    return false;
                }
            }
        }

        return true;
    }

    /**
     * Draws a picture over another one of the same size.
     *
     * @param tint what its colors are multiplied by
     */
    static void draw(BufferedImage target, BufferedImage image, int tint)
    {
        for (int y = 0; y < Math.min(target.getHeight(), image.getHeight()); y++)
        {
            for (int x = 0; x < Math.min(target.getWidth(), image.getWidth()); x++)
            {
                int over = image.getRGB(x, y);
                int under = target.getRGB(x, y);
                int alpha = over >>> 24;
                /* The base stays as opaque as it was: a pattern only colors it */
                int result = Math.max(alpha, under >>> 24) << 24;

                for (int shift = 0; shift < 24; shift += 8)
                {
                    int color = (over >> shift & 0xFF) * (tint >> shift & 0xFF) / 0xFF;

                    result |= (color * alpha + (under >> shift & 0xFF) * (0xFF - alpha)) / 0xFF << shift;
                }

                target.setRGB(x, y, result);
            }
        }
    }
}
