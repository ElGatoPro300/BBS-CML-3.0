package mchorse.bbs_mod.cubic.model;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.collab.sync.CollabAssetSyncClient;
import mchorse.bbs_mod.collab.utils.AssetPaths;
import mchorse.bbs_mod.utils.IOUtils;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Moves and removes the folders of the models in the assets folder, and keeps what was loaded from them in step. */
public final class ModelFolders
{
    private static final long KEYS_TTL_NANOS = 2_000_000_000L;

    private static List<String> cachedKeys;
    private static long cachedAt;

    private ModelFolders()
    {}

    /** The folder of a model or a folder of models, or {@code null} for what is not one the assets folder owns (another pack, or a path that leaves it). */
    public static File resolve(String path)
    {
        String clean = trim(path);

        if (clean.isEmpty() || clean.contains(":") || clean.contains("..") || clean.startsWith("/") || clean.contains("\\"))
        {
            return null;
        }

        Path target = AssetPaths.resolveSafeDelete(BBSMod.getAssetsFolder(), ModelManager.MODELS_PREFIX + clean);

        return target == null ? null : target.toFile();
    }

    /**
     * Whether a model or a folder can be renamed or removed from here: it has to be a folder of the assets folder, and while the game is
     * connected to a server that shares the models only a model that stays on this computer can: the server would bring the old one back.
     * A model that holds other models is left alone, so that removing it does not take them along.
     */
    public static boolean canChange(String path, boolean folder)
    {
        File directory = resolve(path);

        if (directory == null || !directory.isDirectory())
        {
            return false;
        }

        if (CollabAssetSyncClient.isConnected() && (folder || !CollabAssetSyncClient.isLocalOnlyModel(trim(path))))
        {
            return false;
        }

        if (!folder)
        {
            String prefix = trim(path) + "/";

            for (String key : keys())
            {
                if (key.startsWith(prefix))
                {
                    return false;
                }
            }
        }

        return true;
    }

    public static boolean rename(String from, String to, boolean folder)
    {
        String source = trim(from);
        String name = trim(to);
        File directory = resolve(source);
        File target = resolve(name);

        if (directory == null || target == null || !directory.isDirectory() || target.exists() || name.startsWith(source + "/"))
        {
            return false;
        }

        File parent = target.getParentFile();

        if (parent != null && !parent.isDirectory() && !parent.mkdirs())
        {
            return false;
        }

        if (!directory.renameTo(target))
        {
            return false;
        }

        cachedKeys = null;
        forget(source, folder);

        return true;
    }

    /** A folder renamed by a name alone stays where it is; a path says where it goes. */
    public static boolean renameFolder(String from, String to)
    {
        String source = trim(from);
        String name = trim(to);
        int slash = source.lastIndexOf('/');

        return rename(source, name.contains("/") || slash < 0 ? name : source.substring(0, slash + 1) + name, true);
    }

    /** Removes a model with everything in its folder. */
    public static boolean deleteModel(String id)
    {
        File directory = resolve(id);

        if (directory == null || !directory.isDirectory())
        {
            return false;
        }

        IOUtils.deleteFolder(directory);
        cachedKeys = null;
        forget(trim(id), false);

        return !directory.exists();
    }

    /** Removes a folder, and only when nothing is in it. */
    public static boolean deleteFolder(String path)
    {
        File directory = resolve(path);
        String[] content = directory == null ? null : directory.list();

        return content != null && content.length == 0 && directory.delete();
    }

    public static boolean addFolder(String path)
    {
        File directory = resolve(path);

        return directory != null && !directory.exists() && directory.mkdirs();
    }

    /** The folders of the assets folder that hold no model, with a slash at the end, so that the listing shows them. */
    public static List<String> emptyFolders(Collection<String> models)
    {
        List<String> folders = new ArrayList<>();

        collect(new File(BBSMod.getAssetsFolder(), "models"), "", models, folders);

        return folders;
    }

    private static void collect(File directory, String prefix, Collection<String> models, List<String> folders)
    {
        File[] files = directory.listFiles();

        if (files == null)
        {
            return;
        }

        for (File file : files)
        {
            String path = prefix + file.getName();

            /* What is inside a model belongs to the model */
            if (!file.isDirectory() || models.contains(path))
            {
                continue;
            }

            if (models.stream().noneMatch(model -> model.startsWith(path + "/")))
            {
                folders.add(path + "/");
            }

            collect(file, path + "/", models, folders);
        }
    }

    /** The models there are, read from the disk at most once in a while, since the home asks about every selected entry on every frame. */
    private static List<String> keys()
    {
        long now = System.nanoTime();

        if (cachedKeys == null || now - cachedAt > KEYS_TTL_NANOS)
        {
            cachedKeys = BBSModClient.getModels().getAvailableKeys();
            cachedAt = now;
        }

        return cachedKeys;
    }

    private static void forget(String path, boolean folder)
    {
        if (folder)
        {
            BBSModClient.getModels().forgetFolder(path);
        }
        else
        {
            BBSModClient.getModels().forget(path);
        }
    }

    private static String trim(String path)
    {
        String clean = path == null ? "" : path.trim();

        return clean.endsWith("/") ? clean.substring(0, clean.length() - 1) : clean;
    }
}
