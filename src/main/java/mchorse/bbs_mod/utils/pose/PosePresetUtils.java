package mchorse.bbs_mod.utils.pose;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.ui.KeyFavorites;
import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;
import mchorse.bbs_mod.utils.NaturalOrderComparator;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure domain utilities for saved pose presets: bone counts, partial bone-selection
 * merging, and group-scoped favorite key helpers.
 */
public final class PosePresetUtils
{
    private static final String KEY_POSE = "pose";

    public static int countModifiedBones(MapType poseData)
    {
        if (poseData == null || !poseData.has(KEY_POSE))
        {
            return 0;
        }

        MapType poseMap = poseData.getMap(KEY_POSE);
        int count = 0;

        for (String bone : poseMap.keys())
        {
            PoseTransform transform = new PoseTransform();

            transform.fromData(poseMap.getMap(bone));

            if (!transform.isDefault())
            {
                count++;
            }
        }

        return count;
    }

    /**
     * Produce a new pose {@link MapType} that keeps every bone from {@code currentPoseData}
     * except those listed in {@code selectedBones}, which are replaced with the transforms
     * from {@code incomingPoseData} (or reset to default if absent in the incoming preset).
     */
    public static MapType mergeSelectedBones(MapType currentPoseData, MapType incomingPoseData, Collection<String> selectedBones)
    {
        MapType result = currentPoseData != null ? (MapType) currentPoseData.copy() : new MapType();

        if (selectedBones == null || selectedBones.isEmpty())
        {
            return result;
        }

        MapType targetBones = result.has(KEY_POSE) ? result.getMap(KEY_POSE) : new MapType();
        MapType incomingBones = incomingPoseData != null && incomingPoseData.has(KEY_POSE)
            ? incomingPoseData.getMap(KEY_POSE)
            : new MapType();

        for (String bone : selectedBones)
        {
            if (bone == null || bone.isEmpty())
            {
                continue;
            }

            if (incomingBones.has(bone))
            {
                BaseType copy = incomingBones.get(bone).copy();

                targetBones.put(bone, copy);
            }
            else
            {
                targetBones.remove(bone);
            }
        }

        if (targetBones.isEmpty())
        {
            result.remove(KEY_POSE);
        }
        else
        {
            result.put(KEY_POSE, targetBones);
        }

        return result;
    }

    public static String favoriteKey(String group, String presetName)
    {
        if (presetName == null || presetName.isEmpty())
        {
            return "";
        }

        if (group == null || group.isEmpty())
        {
            return presetName;
        }

        return group + "/" + presetName;
    }

    public static boolean isFavorite(ValueStringKeys store, String group, String presetName)
    {
        return KeyFavorites.isFavorite(store, favoriteKey(group, presetName));
    }

    public static boolean toggleFavorite(ValueStringKeys store, String group, String presetName)
    {
        return KeyFavorites.toggle(store, favoriteKey(group, presetName));
    }

    public static void removeFavorite(ValueStringKeys store, String group, String presetName)
    {
        if (store == null)
        {
            return;
        }

        String key = favoriteKey(group, presetName);

        if (key.isEmpty())
        {
            return;
        }

        Set<String> current = store.get();

        if (current != null && current.contains(key))
        {
            Set<String> updated = new HashSet<>(current);

            updated.remove(key);
            store.set(updated);
        }
    }

    public static void renameFavorite(ValueStringKeys store, String group, String oldName, String newName)
    {
        if (store == null)
        {
            return;
        }

        String oldKey = favoriteKey(group, oldName);
        String newKey = favoriteKey(group, newName);

        if (oldKey.isEmpty() || newKey.isEmpty() || oldKey.equals(newKey))
        {
            return;
        }

        Set<String> current = store.get();

        if (current != null && current.contains(oldKey))
        {
            Set<String> updated = new HashSet<>(current);

            updated.remove(oldKey);
            updated.add(newKey);
            store.set(updated);
        }
    }

    public static List<String> filterFavorites(ValueStringKeys store, String group, Collection<String> presetNames)
    {
        List<String> result = new ArrayList<>();

        if (presetNames == null)
        {
            return result;
        }

        for (String name : presetNames)
        {
            if (isFavorite(store, group, name))
            {
                result.add(name);
            }
        }

        result.sort((a, b) -> NaturalOrderComparator.compare(true, a, b));

        return result;
    }

    private PosePresetUtils()
    {}
}
