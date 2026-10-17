package mchorse.bbs_mod.utils.resources;

import java.util.Locale;
import java.util.Set;

/** File formats decoded by the existing STB texture loader. */
public final class ImageFormats
{
    private static final Set<String> EXTENSIONS = Set.of("png", "jpg", "jpeg", "bmp", "tga", "gif", "pnm", "ppm", "pgm");

    private ImageFormats()
    {}

    public static boolean isImage(String path)
    {
        if (path == null)
        {
            return false;
        }

        int query = path.indexOf('?');
        int fragment = path.indexOf('#');
        int end = query < 0 ? path.length() : query;

        if (fragment >= 0)
        {
            end = Math.min(end, fragment);
        }

        String file = path.substring(0, end);
        int dot = file.lastIndexOf('.');
        int separator = Math.max(file.lastIndexOf('/'), file.lastIndexOf('\\'));

        return dot > separator && EXTENSIONS.contains(file.substring(dot + 1).toLowerCase(Locale.ROOT));
    }
}
