package mchorse.bbs_mod.cubic.model.cache;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.bobj.BOBJAction;
import mchorse.bbs_mod.models.cache.BobjBinaryCache;
import mchorse.bbs_mod.models.cache.ModelCacheFingerprint;
import mchorse.bbs_mod.models.cache.ModelCacheFingerprint.Entry;
import mchorse.bbs_mod.models.cache.ObjBinaryCache;
import mchorse.bbs_mod.obj.MeshesOBJ;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.Link;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Client adapter over the pure binary model caches in {@code models.cache}.
 * Computes zero-read file metadata fingerprints from {@link AssetProvider} so any
 * change to source model files automatically invalidates only the affected entry.
 */
public final class ModelDiskCache
{
    private static final String CACHE_SUBDIR = "cache/models";
    /** Raise it when a skinned model of the mod changes: the caches of the players do not notice the ones inside the jar. */
    private static final String BOBJ_MODEL_TAG = "bobj_model_v2";

    private ModelDiskCache()
    {}

    public static boolean isEnabled()
    {
        return BBSSettings.modelDiskCache == null || BBSSettings.modelDiskCache.get();
    }

    public static File getCacheDir()
    {
        return BBSMod.getSettingsPath(CACHE_SUBDIR);
    }

    public static String fingerprint(AssetProvider provider, String tag, Collection<Link> links)
    {
        List<Entry> entries = new ArrayList<>();

        if (links != null)
        {
            for (Link link : links)
            {
                if (link == null)
                {
                    continue;
                }

                File file = provider == null ? null : provider.getFile(link);

                if (file != null && file.isFile())
                {
                    entries.add(new Entry(link.toString(), file.length(), file.lastModified()));
                }
                else
                {
                    /* Built-in classpath/jar resource: immutable for the current build */
                    entries.add(new Entry(link.toString(), -1L, 0L));
                }
            }
        }

        return ModelCacheFingerprint.compute(tag, entries);
    }

    public static String fingerprintSingle(AssetProvider provider, String tag, Link link)
    {
        return link == null ? "" : fingerprint(provider, tag, List.of(link));
    }

    public static BobjBinaryCache.CachedModel readBobjModel(AssetProvider provider, String id, Link modelLink)
    {
        if (!isEnabled() || modelLink == null)
        {
            return null;
        }

        String fp = fingerprintSingle(provider, BOBJ_MODEL_TAG, modelLink);
        File file = new File(getCacheDir(), ModelCacheFingerprint.cacheFileName("bobj", id));

        return BobjBinaryCache.readModel(file, fp);
    }

    public static void writeBobjModel(AssetProvider provider, String id, Link modelLink, BobjBinaryCache.CachedModel data)
    {
        if (!isEnabled() || modelLink == null || data == null)
        {
            return;
        }

        String fp = fingerprintSingle(provider, BOBJ_MODEL_TAG, modelLink);
        File file = new File(getCacheDir(), ModelCacheFingerprint.cacheFileName("bobj", id));

        BobjBinaryCache.writeModel(file, fp, data);
    }

    public static Map<String, BOBJAction> readBobjActions(AssetProvider provider, String bundleId, Collection<Link> links)
    {
        if (!isEnabled() || links == null || links.isEmpty())
        {
            return null;
        }

        String fp = fingerprint(provider, "bobj_actions_v1", links);
        File file = new File(getCacheDir(), ModelCacheFingerprint.cacheFileName("bobj_act", bundleId));

        return BobjBinaryCache.readActions(file, fp);
    }

    public static void writeBobjActions(AssetProvider provider, String bundleId, Collection<Link> links, Map<String, BOBJAction> actions)
    {
        if (!isEnabled() || links == null || links.isEmpty() || actions == null)
        {
            return;
        }

        String fp = fingerprint(provider, "bobj_actions_v1", links);
        File file = new File(getCacheDir(), ModelCacheFingerprint.cacheFileName("bobj_act", bundleId));

        BobjBinaryCache.writeActions(file, fp, actions);
    }

    public static Map<String, MeshesOBJ> readObjMeshes(AssetProvider provider, String id, Collection<Link> links)
    {
        if (!isEnabled() || links == null || links.isEmpty())
        {
            return null;
        }

        String fp = fingerprint(provider, "obj_meshes_v1", links);
        File file = new File(getCacheDir(), ModelCacheFingerprint.cacheFileName("obj", id));

        return ObjBinaryCache.read(file, fp);
    }

    public static void writeObjMeshes(AssetProvider provider, String id, Collection<Link> links, Map<String, MeshesOBJ> map)
    {
        if (!isEnabled() || links == null || links.isEmpty() || map == null || map.isEmpty())
        {
            return;
        }

        String fp = fingerprint(provider, "obj_meshes_v1", links);
        File file = new File(getCacheDir(), ModelCacheFingerprint.cacheFileName("obj", id));

        ObjBinaryCache.write(file, fp, map);
    }

    public static int clearAll()
    {
        File dir = getCacheDir();

        if (dir == null || !dir.isDirectory())
        {
            return 0;
        }

        File[] files = dir.listFiles();

        if (files == null)
        {
            return 0;
        }

        int removed = 0;

        for (File file : files)
        {
            if (file.isFile() && file.delete())
            {
                removed += 1;
            }
        }

        return removed;
    }
}
