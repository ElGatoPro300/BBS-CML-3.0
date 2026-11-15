package mchorse.bbs_mod.collab.utils;

import java.util.Locale;

/**
 * Pure path utilities for deriving model IDs and filtering non-logged skin files.
 */
public final class ModelPathUtils
{
    private ModelPathUtils()
    {}

    /**
     * Skins frequently change during gameplay and should not flood server behavior logs.
     */
    public static boolean isSkinPath(String path)
    {
        if (path == null)
        {
            return false;
        }

        String lower = path.toLowerCase(Locale.ROOT);

        return lower.contains("/skins/")
            || lower.contains("/skin/")
            || lower.endsWith("/skins")
            || lower.endsWith("/skins/")
            || lower.endsWith("/skin")
            || lower.endsWith("/skin/");
    }

    /**
     * Extracts a model ID from an asset path under {@code models/}, or returns {@code null}.
     */
    public static String extractModelId(String relativePath)
    {
        if (relativePath == null || !relativePath.startsWith("models/"))
        {
            return null;
        }

        String after = relativePath.substring("models/".length());
        int slash = after.lastIndexOf('/');

        if (slash < 0)
        {
            return stripModelExtension(after);
        }

        /* Folder names may contain version dots (e.g. "Steve 9.0 Model"), so preserve them verbatim. */
        return after.substring(0, slash);
    }

    private static String stripModelExtension(String file)
    {
        if (file.endsWith(".geo.json"))
        {
            return file.substring(0, file.length() - ".geo.json".length());
        }

        if (file.endsWith(".bbs.json"))
        {
            return file.substring(0, file.length() - ".bbs.json".length());
        }

        return stripExtension(file);
    }

    private static String stripExtension(String value)
    {
        int dot = value.lastIndexOf('.');
        int slash = value.lastIndexOf('/');

        if (dot > slash && dot > 0)
        {
            return value.substring(0, dot);
        }

        return value;
    }
}
