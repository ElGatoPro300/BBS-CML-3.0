package mchorse.bbs_mod.collab.utils;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Pure path-safety predicates and canonical containment checks for synced asset trees.
 */
public final class AssetPaths
{
    public static final String DOWNLOAD_TEMP_SUFFIX = ".bbspart";
    public static final String UPLOAD_TEMP_SUFFIX = ".bbsup";

    private AssetPaths()
    {}

    /**
     * Whether a path or filename belongs to an in-flight sliced transfer temp file.
     */
    public static boolean isTransferTemp(String relativePath)
    {
        return relativePath != null
            && (relativePath.endsWith(DOWNLOAD_TEMP_SUFFIX) || relativePath.endsWith(UPLOAD_TEMP_SUFFIX));
    }

    /**
     * Rejects empty paths, absolute/UNC roots, backslashes, and {@code ..} traversal segments.
     */
    public static boolean isSafeRelative(String relativePath)
    {
        if (relativePath == null || relativePath.isEmpty())
        {
            return false;
        }

        if (relativePath.startsWith("/") || relativePath.startsWith("\\") || relativePath.contains("\\"))
        {
            return false;
        }

        String[] parts = relativePath.split("/", -1);

        for (String part : parts)
        {
            if (part.isEmpty() || ".".equals(part) || "..".equals(part) || part.indexOf(':') >= 0)
            {
                return false;
            }
        }

        return true;
    }

    /**
     * Whether a relative asset path should appear in manifests and inventory reports.
     */
    public static boolean isPublishable(String relativePath)
    {
        return isSafeRelative(relativePath) && !isTransferTemp(relativePath);
    }

    /**
     * Resolves {@code relativePath} strictly inside {@code assetsRoot} without allowing symlink escape.
     */
    public static Path resolveSafe(File assetsRoot, String relativePath)
    {
        if (assetsRoot == null || !isSafeRelative(relativePath))
        {
            return null;
        }

        try
        {
            Path root = assetsRoot.toPath().toAbsolutePath().normalize();
            Path realRoot = Files.exists(root) ? root.toRealPath() : root;
            Path target = root.resolve(relativePath.replace("/", File.separator)).normalize();

            if (!target.startsWith(root))
            {
                return null;
            }

            if (Files.isSymbolicLink(target))
            {
                return null;
            }

            Path cursor = target.getParent();

            while (cursor != null && cursor.startsWith(root) && !cursor.equals(root))
            {
                if (Files.isSymbolicLink(cursor))
                {
                    return null;
                }

                cursor = cursor.getParent();
            }

            if (Files.exists(target))
            {
                Path realTarget = target.toRealPath();

                if (!realTarget.startsWith(realRoot))
                {
                    return null;
                }
            }

            return target;
        }
        catch (IOException e)
        {
            return null;
        }
    }

    /**
     * Variant of {@link #resolveSafe(File, String)} that requires an existing regular file.
     */
    public static File resolveExistingFile(File assetsRoot, String relativePath)
    {
        Path target = resolveSafe(assetsRoot, relativePath);

        if (target == null || !Files.isRegularFile(target))
        {
            return null;
        }

        return target.toFile();
    }

    /**
     * Resolves {@code relativePath} for deletion, keeping {@code assetsRoot} itself protected.
     */
    public static Path resolveSafeDelete(File assetsRoot, String relativePath)
    {
        Path target = resolveSafe(assetsRoot, relativePath);

        if (target == null)
        {
            return null;
        }

        Path root = assetsRoot.toPath().toAbsolutePath().normalize();

        return target.equals(root) ? null : target;
    }
}
