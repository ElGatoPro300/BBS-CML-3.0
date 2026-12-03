package mchorse.bbs_mod.utils.keyframes.texture;

import mchorse.bbs_mod.utils.resources.Pixels;

import java.util.List;

/**
 * The maths of laying images over one another, texel by texel and all layers in one pass. Colors are RGBA packed as
 * {@link Pixels#getRgba} reads them.
 *
 * <p>The {@code _n} and {@code _s} maps follow the color: each layer takes of them the share of the resulting color that comes
 * from it, so an opaque layer brings its own maps and a transparent texel of it leaves the ones below.
 */
public final class TextureComposition
{
    /** The normal map of an image that has none: flat, at the full height. */
    public static final int FLAT_NORMAL = 0x8080FFFF;
    /** The specular map of an image that has none. */
    public static final int NO_SPECULAR = 0;

    /**
     * An image of a composition.
     *
     * @param albedo   its colors
     * @param normal   its {@code _n} map, or {@code null}
     * @param specular its {@code _s} map, or {@code null}
     * @param opacity  from 0 to 1 (the base does not read it)
     * @param useBelow whether it is laid over what is below, or takes its place (the base does not read it)
     */
    public record Source(Pixels albedo, Pixels normal, Pixels specular, float opacity, boolean useBelow)
    {
    }

    private TextureComposition()
    {
    }

    /** The color of a texel of a layer laid over, or in place of, the one below. */
    public static int albedo(int below, int layer, float opacity, boolean useBelow)
    {
        if (!useBelow)
        {
            return TextureTweenBlender.lerpRgba(below, layer, opacity);
        }

        float over = (layer & 0xFF) / 255F * opacity;
        float under = (below & 0xFF) / 255F * (1F - over);
        float alpha = over + under;

        if (alpha <= 0F)
        {
            return 0;
        }

        int red = Math.round(((layer >>> 24) * over + (below >>> 24) * under) / alpha);
        int green = Math.round((((layer >>> 16) & 0xFF) * over + ((below >>> 16) & 0xFF) * under) / alpha);
        int blue = Math.round((((layer >>> 8) & 0xFF) * over + ((below >>> 8) & 0xFF) * under) / alpha);

        return (red << 24) | (green << 16) | (blue << 8) | Math.round(alpha * 255F);
    }

    /** How much of the color {@link #albedo} gives comes from the layer, from 0 to 1. */
    public static float share(int below, int layer, float opacity, boolean useBelow)
    {
        float over = (layer & 0xFF) / 255F * opacity;
        float under = (below & 0xFF) / 255F * (useBelow ? 1F - over : 1F - opacity);
        float sum = over + under;

        return sum <= 0F ? 0F : over / sum;
    }

    public static int normal(int below, int layer, float share)
    {
        if (share <= 0F)
        {
            return below;
        }

        return share >= 1F ? layer : TextureTweenPbr.interpolateNormalPixel(below, layer, share, 255);
    }

    public static int specular(int below, int layer, float share)
    {
        if (share <= 0F)
        {
            return below;
        }

        if (share >= 1F)
        {
            return layer;
        }

        int from = below;
        int to = layer;

        /* LabPBR reads an alpha of 255 as no emission: mixed as it is, it would pass through the brightest values */
        if ((from & 0xFF) != (to & 0xFF))
        {
            from = (from & 0xFFFFFF00) | TextureTweenPbr.sanitizeLabPbrEmissive(from & 0xFF);
            to = (to & 0xFFFFFF00) | TextureTweenPbr.sanitizeLabPbrEmissive(to & 0xFF);
        }

        return TextureTweenPbr.lerpRawRgba(from, to, share);
    }

    /** Whether no texel of the image lets anything behind it show. */
    public static boolean isOpaque(Pixels pixels)
    {
        for (int y = 0; y < pixels.height; y++)
        {
            for (int x = 0; x < pixels.width; x++)
            {
                if ((pixels.getRgba(x, y) & 0xFF) != 0xFF)
                {
                    return false;
                }
            }
        }

        return true;
    }

    /**
     * Composes the layers, bottom first, over the base. Images of other sizes are sampled to the size of the destination.
     *
     * @param base     the image at the bottom, or {@code null} for nothing
     * @param normal   where the {@code _n} map goes, or {@code null} when no image has one
     * @param specular where the {@code _s} map goes, or {@code null} when no image has one
     */
    public static void compose(Source base, List<Source> layers, Pixels albedo, Pixels normal, Pixels specular)
    {
        int width = albedo.width;
        int height = albedo.height;

        for (int y = 0; y < height; y++)
        {
            for (int x = 0; x < width; x++)
            {
                int color = base == null ? 0 : sample(base.albedo(), x, y, width, height, 0);
                int bump = normal == null ? 0 : sample(base == null ? null : base.normal(), x, y, width, height, FLAT_NORMAL);
                int shine = specular == null ? 0 : sample(base == null ? null : base.specular(), x, y, width, height, NO_SPECULAR);

                for (int i = 0, c = layers.size(); i < c; i++)
                {
                    Source layer = layers.get(i);
                    int own = sample(layer.albedo(), x, y, width, height, 0);

                    if (normal != null || specular != null)
                    {
                        float share = share(color, own, layer.opacity(), layer.useBelow());

                        if (normal != null)
                        {
                            bump = normal(bump, sample(layer.normal(), x, y, width, height, FLAT_NORMAL), share);
                        }

                        if (specular != null)
                        {
                            shine = specular(shine, sample(layer.specular(), x, y, width, height, NO_SPECULAR), share);
                        }
                    }

                    color = albedo(color, own, layer.opacity(), layer.useBelow());
                }

                /* Where nothing is drawn, the maps say nothing */
                boolean empty = (color & 0xFF) == 0;

                albedo.setRgba(x, y, color);

                if (normal != null)
                {
                    normal.setRgba(x, y, empty ? 0 : bump);
                }

                if (specular != null)
                {
                    specular.setRgba(x, y, empty ? 0 : shine);
                }
            }
        }
    }

    private static int sample(Pixels pixels, int x, int y, int width, int height, int missing)
    {
        return pixels == null ? missing : TextureTweenBlender.sampleNearest(pixels, x, y, width, height);
    }
}
