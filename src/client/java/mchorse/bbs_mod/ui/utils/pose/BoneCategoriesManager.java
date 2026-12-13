package mchorse.bbs_mod.ui.utils.pose;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The bone categories the user made, per pose group, saved in {@code bone_categories.json}:
 * <pre>
 * {"poseGroup": {"Category A": ["bone1", "bone2"], "Category B": ["bone3"]}}
 * </pre>
 */
public class BoneCategoriesManager
{
    private static final String FILE_NAME = "bone_categories.json";

    private final Map<String, Map<String, List<String>>> cache = new HashMap<>();

    public BoneCategoriesManager()
    {
        this.load();
    }

    private File getFile()
    {
        return BBSMod.getSettingsPath(FILE_NAME);
    }

    private void load()
    {
        try
        {
            BaseType type = DataToString.read(this.getFile());

            if (type == null || !type.isMap())
            {
                return;
            }

            MapType map = (MapType) type;

            for (String group : map.keys())
            {
                MapType categories = map.getMap(group);
                Map<String, List<String>> loaded = new LinkedHashMap<>();

                if (categories != null)
                {
                    for (String name : categories.keys())
                    {
                        ListType list = categories.getList(name);
                        List<String> bones = new ArrayList<>();

                        if (list != null)
                        {
                            for (int i = 0; i < list.size(); i++)
                            {
                                bones.add(list.getString(i));
                            }
                        }

                        loaded.put(name, bones);
                    }
                }

                this.cache.put(group, loaded);
            }
        }
        catch (IOException e)
        {
            /* No file yet or it cannot be read: there are no categories */
        }
    }

    private void save()
    {
        MapType root = new MapType();

        for (Map.Entry<String, Map<String, List<String>>> group : this.cache.entrySet())
        {
            MapType categories = new MapType();

            for (Map.Entry<String, List<String>> category : group.getValue().entrySet())
            {
                ListType bones = new ListType();

                for (String bone : category.getValue())
                {
                    bones.addString(bone);
                }

                categories.put(category.getKey(), bones);
            }

            root.put(group.getKey(), categories);
        }

        DataToString.writeSilently(this.getFile(), root, true);
    }

    private Map<String, List<String>> getGroup(String groupKey)
    {
        return this.cache.computeIfAbsent(groupKey, (key) -> new LinkedHashMap<>());
    }

    public List<String> getCategories(String groupKey)
    {
        return new ArrayList<>(this.getGroup(groupKey).keySet());
    }

    public List<String> getBones(String groupKey, String category)
    {
        return new ArrayList<>(this.getGroup(groupKey).getOrDefault(category, Collections.emptyList()));
    }

    public void addCategory(String groupKey, String category)
    {
        this.getGroup(groupKey).putIfAbsent(category, new ArrayList<>());
        this.save();
    }

    public void removeCategory(String groupKey, String category)
    {
        this.getGroup(groupKey).remove(category);
        this.save();
    }

    public void renameCategory(String groupKey, String oldName, String newName)
    {
        Map<String, List<String>> categories = this.getGroup(groupKey);

        if (Objects.equals(oldName, newName) || categories.containsKey(newName))
        {
            return;
        }

        List<String> bones = categories.remove(oldName);

        categories.put(newName, bones == null ? new ArrayList<>() : bones);
        this.save();
    }

    public void addBone(String groupKey, String category, String bone)
    {
        List<String> bones = this.getGroup(groupKey).computeIfAbsent(category, (key) -> new ArrayList<>());

        if (!bones.contains(bone))
        {
            bones.add(bone);
            this.save();
        }
    }

    public void removeBone(String groupKey, String category, String bone)
    {
        List<String> bones = this.getGroup(groupKey).get(category);

        if (bones != null && bones.remove(bone))
        {
            this.save();
        }
    }
}
