package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenPbr;
import mchorse.bbs_mod.utils.resources.LinkUtils;
import mchorse.bbs_mod.utils.resources.Pixels;

import java.util.HashMap;
import java.util.Map;

/** The average color of the images, each worked out once from its file. A texel counts by how much it is seen. */
final class TextureAverages
{
    /** The most texels that are looked at along each side: a big image gives the same with some of them left out. */
    private static final int MOST = 128;

    private final TextureTweenSourceCache sources;
    private final Map<Link, Integer> known = new HashMap<>();

    TextureAverages(TextureTweenSourceCache sources)
    {
        this.sources = sources;
    }

    /** @return packed RGB, or -1 for an image that cannot be read, or where nothing is seen */
    int of(Link link)
    {
        Integer known = this.known.get(link);

        if (known == null)
        {
            known = this.read(link);
            this.known.put(LinkUtils.copy(link), known);
        }

        return known;
    }

    private int read(Link link)
    {
        Pixels pixels = this.sources.getPixels(link);

        if (pixels == null)
        {
            return -1;
        }

        int stepX = Math.max(1, pixels.width / MOST);
        int stepY = Math.max(1, pixels.height / MOST);
        double r = 0D;
        double g = 0D;
        double b = 0D;
        double seen = 0D;

        for (int y = 0; y < pixels.height; y += stepY)
        {
            for (int x = 0; x < pixels.width; x += stepX)
            {
                Color color = pixels.getColor(x, y);

                r += color.r * color.a;
                g += color.g * color.a;
                b += color.b * color.a;
                seen += color.a;
            }
        }

        return seen > 0D ? new Color((float) (r / seen), (float) (g / seen), (float) (b / seen)).getRGBColor() : -1;
    }

    void invalidate(Link link)
    {
        this.known.keySet().removeIf((known) -> TextureTweenPbr.matchesLinkOrCompanion(known, link));
    }

    void clear()
    {
        this.known.clear();
    }
}
