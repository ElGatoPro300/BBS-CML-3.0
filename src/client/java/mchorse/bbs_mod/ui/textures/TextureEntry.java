package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.StringUtils;

/**
 * One item a texture browser displays in its grid: a folder or a texture file.
 */
public record TextureEntry(Link link, String name, boolean folder, String caption)
{
    public static TextureEntry of(Link link)
    {
        boolean folder = link.path.endsWith("/");
        String name = StringUtils.fileName(link.path).replace("/", "");

        return new TextureEntry(link, name, folder, name);
    }

    /** A root entry: one of the sources (assets, http, etc.), shown as a folder. */
    public static TextureEntry source(String source)
    {
        return new TextureEntry(new Link(source, ""), source, true, source);
    }

    public static TextureEntry hit(Link link, Link root)
    {
        String name = StringUtils.fileName(link.path);
        String caption = (root != null && link.path.startsWith(root.path))
            ? link.path.substring(root.path.length())
            : link.toString();

        return new TextureEntry(link, name, false, caption);
    }

    public boolean isFile()
    {
        return !this.folder;
    }

    public TextureEntry withCaption(String caption)
    {
        return new TextureEntry(this.link, this.name, this.folder, caption);
    }

    /** Folders are addressed with a trailing slash, as listed by the provider. */
    public static Link folderLink(Link link)
    {
        if (link == null)
        {
            return new Link("", "");
        }

        if (link.path.isEmpty() || link.path.endsWith("/"))
        {
            return link;
        }

        return new Link(link.source, link.path + "/");
    }
}
