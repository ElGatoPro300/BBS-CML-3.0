package mchorse.bbs_mod.utils.resources;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.StringUtils;

/** The links of the PBR companions of a texture (its {@code _n.png} and {@code _s.png}). */
public final class PbrLinks
{
    public static final String NORMAL = "_n.png";
    public static final String SPECULAR = "_s.png";

    private PbrLinks()
    {}

    /**
     * @return the link with its extension replaced by the suffix; a multi link is copied with the suffix on each of its textures
     */
    public static Link suffixed(Link link, String suffix)
    {
        if (link instanceof MultiLink multiLink)
        {
            MultiLink copy = (MultiLink) multiLink.copy();

            for (FilteredLink child : copy.children)
            {
                if (child.path != null)
                {
                    child.path = suffixed(child.path, suffix);
                }
            }

            return copy;
        }

        return new Link(link.source, StringUtils.removeExtension(link.path) + suffix);
    }
}
