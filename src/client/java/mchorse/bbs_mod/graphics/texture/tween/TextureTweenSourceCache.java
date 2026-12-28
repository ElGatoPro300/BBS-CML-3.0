package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenPbr;
import mchorse.bbs_mod.utils.resources.FilteredLink;
import mchorse.bbs_mod.utils.resources.LinkUtils;
import mchorse.bbs_mod.utils.resources.MultiLink;
import mchorse.bbs_mod.utils.resources.Pixels;
import mchorse.bbs_mod.utils.resources.TextureProcessor;

import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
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
            Pixels pixels = link instanceof MultiLink multiLink
                ? this.loadMultiLinkPixels(multiLink, silent)
                : BBSModClient.getTextures().getPixels(link);

            if (pixels != null && pixels.getBuffer() != null)
            {
                this.loadedPixels.put(LinkUtils.copy(link), pixels);
                return pixels;
            }
        }
        catch (Exception ignored)
        {}

        this.missingLinks.add(LinkUtils.copy(link));

        return null;
    }

    /**
     * Composites a {@link MultiLink} directly into {@link Pixels} so tweening works even when
     * multiskin multithreading is enabled (where {@code MultiLinkThread} returns {@code null}).
     */
    private Pixels loadMultiLinkPixels(MultiLink multiLink, boolean silent)
    {
        if (multiLink.children.isEmpty())
        {
            return null;
        }

        MultiLink loadable = new MultiLink();

        for (FilteredLink child : multiLink.children)
        {
            if (child == null || child.path == null)
            {
                continue;
            }

            if (this.hasReadableAsset(child.path))
            {
                loadable.children.add(child.copyFiltered());
            }
        }

        if (loadable.children.isEmpty())
        {
            return null;
        }

        try
        {
            Pixels result = TextureProcessor.process(loadable);

            return result != null && result.width > 0 && result.height > 0 ? result : null;
        }
        catch (Exception e)
        {
            if (!silent)
            {
                e.printStackTrace();
            }

            return null;
        }
    }

    private boolean hasReadableAsset(Link link)
    {
        if (link instanceof MultiLink nested)
        {
            for (FilteredLink child : nested.children)
            {
                if (child != null && child.path != null && this.hasReadableAsset(child.path))
                {
                    return true;
                }
            }

            return false;
        }

        try (InputStream stream = BBSMod.getProvider().getAsset(link))
        {
            return stream != null;
        }
        catch (Exception ignored)
        {
            return false;
        }
    }

    /** Forgets that an image could not be read. */
    void retry(Link link)
    {
        this.missingLinks.remove(link);
    }

    public void invalidate(Link link)
    {
        if (link == null)
        {
            return;
        }

        Iterator<Map.Entry<Link, Pixels>> loadedIt = this.loadedPixels.entrySet().iterator();

        while (loadedIt.hasNext())
        {
            Map.Entry<Link, Pixels> entry = loadedIt.next();

            if (TextureTweenPbr.matchesLinkOrCompanion(entry.getKey(), link))
            {
                Pixels removed = entry.getValue();

                if (removed != null)
                {
                    removed.delete();
                }

                loadedIt.remove();
            }
        }

        this.missingLinks.removeIf((candidate) -> TextureTweenPbr.matchesLinkOrCompanion(candidate, link));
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
