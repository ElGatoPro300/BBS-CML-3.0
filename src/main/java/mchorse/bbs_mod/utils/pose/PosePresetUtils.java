package mchorse.bbs_mod.utils.pose;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.ui.KeyFavorites;
import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;
import mchorse.bbs_mod.utils.NaturalOrderComparator;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure domain utilities for saved pose presets: bone counts, partial bone-selection
 * merging, per-model categories, and group-scoped favorite key helpers.
 */
public final class PosePresetUtils
{
    public static final String KEY_CATEGORY = "category";
    public static final String FILTER_ALL = "";
    public static final String FILTER_UNCATEGORIZED = "__uncategorized__";

    private static final String KEY_POSE = "pose";
    private static final String CATEGORY_SEPARATOR = "::";
    private static final int[] CATEGORY_PALETTE = new int[] {
        0x4FA8F5, 0x4FC48A, 0xF5B942, 0xE6649B, 0xB873F5,
        0x38C6C8, 0xF58A4E, 0x7FA4F5, 0x9AD45D, 0xE57373
    };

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

    public static String normalizeCategory(String category)
    {
        if (category == null)
        {
            return "";
        }

        String trimmed = category.trim().replace(CATEGORY_SEPARATOR, " ");

        if (trimmed.isEmpty() || FILTER_UNCATEGORIZED.equals(trimmed))
        {
            return "";
        }

        return trimmed;
    }

    public static String getCategory(MapType poseData)
    {
        if (poseData == null || !poseData.has(KEY_CATEGORY))
        {
            return "";
        }

        return normalizeCategory(poseData.getString(KEY_CATEGORY));
    }

    public static MapType withCategory(MapType poseData, String category)
    {
        MapType result = poseData != null ? (MapType) poseData.copy() : new MapType();
        String normalized = normalizeCategory(category);

        if (normalized.isEmpty())
        {
            result.remove(KEY_CATEGORY);
        }
        else
        {
            result.putString(KEY_CATEGORY, normalized);
        }

        return result;
    }

    public static int colorForCategory(String category)
    {
        String normalized = normalizeCategory(category);

        if (normalized.isEmpty())
        {
            return 0x8F9BB3;
        }

        return CATEGORY_PALETTE[Math.floorMod(normalized.hashCode(), CATEGORY_PALETTE.length)];
    }

    public static String categoryStoreKey(String group, String category)
    {
        String normalized = normalizeCategory(category);

        if (group == null || group.isEmpty() || normalized.isEmpty())
        {
            return "";
        }

        return group + CATEGORY_SEPARATOR + normalized;
    }

    public static void addStoredCategory(ValueStringKeys store, String group, String category)
    {
        if (store == null)
        {
            return;
        }

        String key = categoryStoreKey(group, category);

        if (key.isEmpty())
        {
            return;
        }

        Set<String> current = store.get();

        if (current != null && current.contains(key))
        {
            return;
        }

        Set<String> updated = current == null ? new HashSet<>() : new HashSet<>(current);

        updated.add(key);
        store.set(updated);
    }

    public static void removeStoredCategory(ValueStringKeys store, String group, String category)
    {
        if (store == null)
        {
            return;
        }

        String key = categoryStoreKey(group, category);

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

    public static void renameStoredCategory(ValueStringKeys store, String group, String oldCategory, String newCategory)
    {
        if (store == null)
        {
            return;
        }

        String oldKey = categoryStoreKey(group, oldCategory);
        String newKey = categoryStoreKey(group, newCategory);

        if (oldKey.isEmpty() || newKey.isEmpty() || oldKey.equals(newKey))
        {
            return;
        }

        Set<String> current = store.get();
        Set<String> updated = current == null ? new HashSet<>() : new HashSet<>(current);

        updated.remove(oldKey);
        updated.add(newKey);
        store.set(updated);
    }

    public static List<String> collectCategories(MapType groupData, ValueStringKeys store, String group)
    {
        Set<String> categories = new LinkedHashSet<>();

        if (groupData != null)
        {
            for (String key : groupData.keys())
            {
                String cat = getCategory(groupData.getMap(key));

                if (!cat.isEmpty())
                {
                    categories.add(cat);
                }
            }
        }

        if (store != null && group != null && !group.isEmpty())
        {
            String prefix = group + CATEGORY_SEPARATOR;
            Set<String> stored = store.get();

            if (stored != null)
            {
                for (String entry : stored)
                {
                    if (entry != null && entry.startsWith(prefix))
                    {
                        String cat = normalizeCategory(entry.substring(prefix.length()));

                        if (!cat.isEmpty())
                        {
                            categories.add(cat);
                        }
                    }
                }
            }
        }

        List<String> list = new ArrayList<>(categories);

        list.sort((a, b) -> NaturalOrderComparator.compare(true, a, b));

        return list;
    }

    public static List<String> filterByCategory(MapType groupData, Collection<String> presetNames, String categoryFilter)
    {
        List<String> result = new ArrayList<>();

        if (presetNames == null)
        {
            return result;
        }

        if (categoryFilter == null || FILTER_ALL.equals(categoryFilter))
        {
            result.addAll(presetNames);

            return result;
        }

        boolean wantUncategorized = FILTER_UNCATEGORIZED.equals(categoryFilter);

        for (String name : presetNames)
        {
            String cat = groupData != null && groupData.has(name) ? getCategory(groupData.getMap(name)) : "";

            if (wantUncategorized ? cat.isEmpty() : categoryFilter.equals(cat))
            {
                result.add(name);
            }
        }

        return result;
    }

    public static int countInCategory(MapType groupData, Collection<String> presetNames, String categoryFilter)
    {
        return filterByCategory(groupData, presetNames, categoryFilter).size();
    }

    /**
     * Reassigns every pose in {@code groupData} belonging to {@code oldCategory} to {@code newCategory}
     * (or removes its category if {@code newCategory} is empty). Returns the number of modified poses.
     */
    public static int replaceCategoryInGroup(MapType groupData, String oldCategory, String newCategory)
    {
        String normalizedOld = normalizeCategory(oldCategory);

        if (groupData == null || normalizedOld.isEmpty())
        {
            return 0;
        }

        String normalizedNew = normalizeCategory(newCategory);
        int modified = 0;

        for (String key : new ArrayList<>(groupData.keys()))
        {
            MapType entry = groupData.getMap(key);

            if (normalizedOld.equals(getCategory(entry)))
            {
                if (normalizedNew.isEmpty())
                {
                    entry.remove(KEY_CATEGORY);
                }
                else
                {
                    entry.putString(KEY_CATEGORY, normalizedNew);
                }

                modified += 1;
            }
        }

        return modified;
    }

    private PosePresetUtils()
    {}
}
