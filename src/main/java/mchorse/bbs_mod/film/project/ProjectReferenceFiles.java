package mchorse.bbs_mod.film.project;

import mchorse.bbs_mod.utils.resources.StructureIds;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Turns references into the asset paths they stand for, and moved asset paths back into references. */
public final class ProjectReferenceFiles
{
    public static final String ASSETS = "assets:";
    public static final String FONTS = "fonts";

    private static final String MODELS_PREFIX = "models/";
    private static final String PARTICLES_PREFIX = "particles/";
    private static final String PARTICLES_SUFFIX = ".json";
    private static final String FONTS_PREFIX = FONTS + "/";
    private static final List<String> FONT_EXTENSIONS = List.of(".ttf", ".otf");

    private ProjectReferenceFiles()
    {}

    /**
     * @param fonts the asset paths where a font can be
     * @return the path of the asset (a file or a folder), or null when the reference is not of an asset or its font is missing
     */
    public static String path(ReferenceRole role, String value, Collection<String> fonts)
    {
        return switch (role)
        {
            case ASSET -> value.substring(ASSETS.length());
            case MODEL -> MODELS_PREFIX + value;
            case PARTICLE -> PARTICLES_PREFIX + value + PARTICLES_SUFFIX;
            case STRUCTURE -> StructureIds.isAsset(value) ? StructureIds.assetPath(value) : null;
            case STRUCTURE_FILE -> value;
            case FONT -> font(value, fonts);
            case RELATIVE -> null;
        };
    }

    /** The font manager reads only the files directly in the folder, and ignores the case of their names. */
    private static String font(String name, Collection<String> files)
    {
        for (String file : files)
        {
            if (isFont(file) && fontName(file).equalsIgnoreCase(name.trim()))
            {
                return file;
            }
        }

        return null;
    }

    private static boolean isFont(String file)
    {
        String lower = file.toLowerCase(Locale.ROOT);

        return file.startsWith(FONTS_PREFIX) && file.indexOf('/', FONTS_PREFIX.length()) < 0
            && FONT_EXTENSIONS.stream().anyMatch(lower::endsWith);
    }

    private static String fontName(String file)
    {
        return file.substring(FONTS_PREFIX.length(), file.lastIndexOf('.'));
    }

    /** @return the reference to the place its asset was moved to, or the same one when it is not among the moved files */
    public static String relocate(ReferenceRole role, String value, Map<String, String> paths)
    {
        String source = path(role, value, paths.keySet());
        String target = source == null ? null : moved(source, paths);

        if (target == null)
        {
            return value;
        }

        return switch (role)
        {
            case ASSET -> ASSETS + target;
            case MODEL -> target.substring(MODELS_PREFIX.length());
            case PARTICLE -> target.substring(PARTICLES_PREFIX.length(), target.length() - PARTICLES_SUFFIX.length());
            case STRUCTURE -> StructureIds.assetId(target);
            case STRUCTURE_FILE -> target;
            case FONT -> fontName(target);
            case RELATIVE -> value;
        };
    }

    /** A folder is not among the moved files, so its place comes from any file inside of it. */
    private static String moved(String source, Map<String, String> paths)
    {
        String exact = paths.get(source);

        if (exact != null)
        {
            return exact;
        }

        for (Map.Entry<String, String> entry : paths.entrySet())
        {
            String inside = entry.getKey().startsWith(source + "/") ? entry.getKey().substring(source.length()) : null;

            if (inside != null && entry.getValue().endsWith(inside))
            {
                return entry.getValue().substring(0, entry.getValue().length() - inside.length());
            }
        }

        return null;
    }
}
