package mchorse.bbs_mod.ui.dashboard.openasset;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.resources.Link;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * Flat asset-path listings under {@code assets/models} and {@code assets/audio}.
 */
public final class OpenAssetAssetCatalog
{
    private OpenAssetAssetCatalog()
    {}

    /**
     * The models that can be loaded, plus the folders they are sorted into.
     *
     * <p>A model is itself a folder of files, so the tree has to stop at one: everything
     * inside is what makes up that model rather than more of the listing. A folder that
     * is a model, or sits inside one, is left out and the model stands in its place.</p>
     */
    public static Collection<String> listModels()
    {
        Set<String> keys = new HashSet<>(BBSModClient.getModels().getAvailableKeys());
        Set<String> names = new HashSet<>(keys);

        for (String path : listAssets("models"))
        {
            if (path.endsWith("/") && !isModelPath(path.substring(0, path.length() - 1), keys))
            {
                names.add(path);
            }
        }

        return names;
    }

    public static Collection<String> listAudios()
    {
        Set<String> names = new HashSet<>();

        for (String path : listAssets("audio"))
        {
            String lower = path.toLowerCase();

            if (path.endsWith("/") || lower.endsWith(".ogg") || lower.endsWith(".wav"))
            {
                names.add(path);
            }
        }

        return names;
    }

    /**
     * Everything the provider has under an assets folder, with that folder's own name
     * taken off the front. Folders come back with a trailing slash, which is how the
     * listing tells them apart, and is also the only way an empty one is ever seen.
     */
    public static Collection<String> listAssets(String prefix)
    {
        Set<String> names = new HashSet<>();
        String start = prefix + "/";

        for (Link link : BBSMod.getProvider().getLinksFromPath(Link.assets(prefix), true))
        {
            String path = link.path;

            if (path.startsWith(start) && path.length() > start.length())
            {
                names.add(path.substring(start.length()));
            }
        }

        return names;
    }

    /** Whether a folder is a model, or lives under one. */
    private static boolean isModelPath(String path, Set<String> keys)
    {
        while (!path.isEmpty())
        {
            if (keys.contains(path))
            {
                return true;
            }

            int slash = path.lastIndexOf('/');

            if (slash < 0)
            {
                break;
            }

            path = path.substring(0, slash);
        }

        return false;
    }
}
