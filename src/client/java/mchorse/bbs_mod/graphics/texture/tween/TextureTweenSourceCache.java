package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.resources.Pixels;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class TextureTweenSourceCache
{
    private final Map<Link, Pixels> loadedPixels = new HashMap<>();
    private final Set<Link> missingLinks = new HashSet<>();

    public Pixels getPixels(Link link)
    {
        return this.getPixels(link, false);
    }

    public Pixels getOptionalPixels(Link link)
    {
        return this.getPixels(link, true);
    }

    private Pixels getPixels(Link link, boolean silent)
    {
        if (link == null || this.missingLinks.contains(link))
        {
            return null;
        }

        Pixels cached = this.loadedPixels.get(link);

        if (cached != null)
        {
            return cached;
        }

        try
        {
            Pixels pixels = BBSModClient.getTextures().getPixels(link);

            if (pixels != null && pixels.getBuffer() != null)
            {
                this.loadedPixels.put(link, pixels);
                return pixels;
            }
        }
        catch (Exception ignored)
        {}

        this.missingLinks.add(link);

        if (!silent)
        {
            this.missingLinks.add(link);
        }

        return null;
    }

    public void invalidate(Link link)
    {
        if (link == null)
        {
            return;
        }

        Pixels removed = this.loadedPixels.remove(link);

        if (removed != null)
        {
            removed.delete();
        }

        this.missingLinks.remove(link);
    }

    public void clear()
    {
        for (Pixels pixels : this.loadedPixels.values())
        {
            if (pixels != null)
            {
                pixels.delete();
            }
        }

        this.loadedPixels.clear();
        this.missingLinks.clear();
    }
}
