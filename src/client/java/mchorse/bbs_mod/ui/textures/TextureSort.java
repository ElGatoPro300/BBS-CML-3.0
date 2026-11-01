package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.NaturalOrderComparator;

import java.io.File;
import java.util.Comparator;
import java.util.Locale;
import java.util.Map;

/**
 * How a texture browser orders textures and folders. Folders always come first.
 */
public enum TextureSort
{
    NAME("name", Icons.FONT, UIKeys.TEXTURES_BROWSER_SORT_NAME, (a, b) -> NaturalOrderComparator.compare(true, a.caption(), b.caption())),
    DATE("date", Icons.TIME, UIKeys.TEXTURES_BROWSER_SORT_DATE, (a, b) -> Long.compare(modified(b), modified(a))),
    DIMENSIONS("dimensions", Icons.IMAGE, UIKeys.TEXTURES_BROWSER_DIMENSIONS, (a, b) -> 0),
    FORMAT("format", Icons.PROPERTIES, UIKeys.TEXTURES_BROWSER_FORMAT, (a, b) -> extension(a).compareTo(extension(b))),
    SIZE("size", Icons.PROPERTIES, UIKeys.TEXTURES_BROWSER_SORT_SIZE, (a, b) -> Long.compare(length(b), length(a)));

    public final String id;
    public final Icon icon;
    public final IKey label;

    private final Comparator<TextureEntry> comparator;

    TextureSort(String id, Icon icon, IKey label, Comparator<TextureEntry> comparator)
    {
        this.id = id;
        this.icon = icon;
        this.label = label;
        this.comparator = comparator;
    }

    public static TextureSort byId(String id)
    {
        for (TextureSort sort : values())
        {
            if (sort.id.equals(id))
            {
                return sort;
            }
        }

        return NAME;
    }

    public int compare(TextureEntry a, TextureEntry b)
    {
        if (a.folder() != b.folder())
        {
            return a.folder() ? -1 : 1;
        }

        if (a.folder())
        {
            return NaturalOrderComparator.compare(true, a.caption(), b.caption());
        }

        int result = this.comparator.compare(a, b);

        return result != 0 ? result : NaturalOrderComparator.compare(true, a.caption(), b.caption());
    }

    public int compare(TextureEntry a, TextureEntry b, Map<Link, TextureBrowserListing.Metadata> metadata)
    {
        TextureBrowserListing.Metadata first = metadata.getOrDefault(a.link(), TextureBrowserListing.Metadata.EMPTY);
        TextureBrowserListing.Metadata second = metadata.getOrDefault(b.link(), TextureBrowserListing.Metadata.EMPTY);
        int result = switch (this)
        {
            case DATE -> Long.compare(first.modified(), second.modified());
            case SIZE -> Long.compare(first.size(), second.size());
            case DIMENSIONS -> Long.compare((long) first.width() * first.height(), (long) second.width() * second.height());
            case FORMAT -> extension(a).compareTo(extension(b));
            case NAME -> NaturalOrderComparator.compare(true, a.caption(), b.caption());
        };

        return result != 0 ? result : NaturalOrderComparator.compare(true, a.caption(), b.caption());
    }

    private static String extension(TextureEntry entry)
    {
        int dot = entry.name().lastIndexOf('.');
        return dot < 0 ? "" : entry.name().substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static long modified(TextureEntry entry)
    {
        File file = TextureFiles.file(entry.link());

        return file == null ? 0L : file.lastModified();
    }

    private static long length(TextureEntry entry)
    {
        File file = TextureFiles.file(entry.link());

        return file == null ? 0L : file.length();
    }
}
