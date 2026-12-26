package mchorse.bbs_mod.utils.resources;

import java.util.List;
import java.util.Locale;

/** The ids of the structures: {@code assets:} ones are files of the structures folder, and the default extension is left out. */
public final class StructureIds
{
    public static final String FOLDER = "structures";
    public static final String ASSETS_PREFIX = "assets:";
    public static final String DEFAULT_EXTENSION = ".nbt";

    private static final List<String> EXTENSIONS = List.of(DEFAULT_EXTENSION, ".schem", ".litematic");

    private StructureIds()
    {}

    public static boolean isSupportedFile(String name)
    {
        String lower = name.toLowerCase(Locale.ROOT);

        return EXTENSIONS.stream().anyMatch(lower::endsWith);
    }

    public static String withExtension(String path)
    {
        return isSupportedFile(path) ? path : path + DEFAULT_EXTENSION;
    }

    public static String stripDefaultExtension(String path)
    {
        return path.toLowerCase(Locale.ROOT).endsWith(DEFAULT_EXTENSION)
            ? path.substring(0, path.length() - DEFAULT_EXTENSION.length())
            : path;
    }

    public static boolean isAsset(String id)
    {
        return id.startsWith(ASSETS_PREFIX);
    }

    /** @return the path of the file among the assets of an {@code assets:} id */
    public static String assetPath(String id)
    {
        return FOLDER + "/" + withExtension(id.substring(ASSETS_PREFIX.length()));
    }

    /** @return the id of a file of the structures folder of the assets */
    public static String assetId(String path)
    {
        return ASSETS_PREFIX + stripDefaultExtension(path.substring(FOLDER.length() + 1));
    }
}
