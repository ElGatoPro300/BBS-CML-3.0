package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenPbr;
import mchorse.bbs_mod.utils.resources.FilteredLink;
import mchorse.bbs_mod.utils.resources.LinkUtils;
import mchorse.bbs_mod.utils.resources.MultiLink;
import mchorse.bbs_mod.utils.resources.Pixels;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** The average color of the images, or of what some faces show of them, each worked out once from its file. A texel counts by how much it is seen. */
final class TextureAverages
{
    /** The most texels that are looked at along each side: a big image gives the same with some of them left out. */
    private static final int MOST = 128;
    /** How many more times an image that could not be read is asked for, and how long until the first of them, in milliseconds: each one waits twice as much. */
    private static final int RETRIES = 6;
    private static final long WAIT = 500L;

    private final TextureTweenSourceCache sources;
    private final Map<Link, Image> images = new HashMap<>();

    private static final class Image
    {
        private final Map<PaintedFaces, Integer> faces = new WeakHashMap<>();
        private Integer whole;
        private int misses;
        private long again;
    }

    private static int wholeOf(Pixels pixels)
    {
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

    /** Asking for one of these again would wait for the network. */
    private static boolean isRemote(Link link)
    {
        if (link instanceof MultiLink multi)
        {
            for (FilteredLink child : multi.children)
            {
                if (child != null && child.path != null && isRemote(child.path))
                {
                    return true;
                }
            }

            return false;
        }

        return link.source != null && link.source.startsWith("http");
    }

    TextureAverages(TextureTweenSourceCache sources)
    {
        this.sources = sources;
    }

    /**
     * @param faces where to look, or {@code null} for the whole image
     * @return packed RGB, or -1 for an image that cannot be read, or where nothing is seen
     */
    int of(Link link, PaintedFaces faces)
    {
        Image image = this.images.get(link);

        if (image == null)
        {
            image = new Image();
            this.images.put(LinkUtils.copy(link), image);
        }

        Integer known = faces == null ? image.whole : image.faces.get(faces);

        if (known != null)
        {
            return known;
        }

        Pixels pixels = this.read(link, image);

        if (pixels == null)
        {
            return -1;
        }

        int color = faces == null ? wholeOf(pixels) : faces.average(pixels);

        if (faces == null)
        {
            image.whole = color;
        }
        else
        {
            image.faces.put(faces, color);
        }

        return color;
    }

    private Pixels read(Link link, Image image)
    {
        long now = System.currentTimeMillis();

        if (image.misses > 0)
        {
            if (image.misses > RETRIES || now < image.again)
            {
                return null;
            }

            this.sources.retry(link);
        }

        Pixels pixels = this.sources.getPixels(link);

        if (pixels == null)
        {
            image.again = now + (WAIT << image.misses);
            image.misses = isRemote(link) ? RETRIES + 1 : image.misses + 1;
        }

        return pixels;
    }

    void invalidate(Link link)
    {
        this.images.keySet().removeIf((known) -> TextureTweenPbr.matchesLinkOrCompanion(known, link));
    }

    void clear()
    {
        this.images.clear();
    }
}
