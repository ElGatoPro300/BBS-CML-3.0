package mchorse.bbs_mod.settings.values.ui;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Immutable per-pose-group preferences; independent of models, UI and game classes. */
public final class ValueBoneMarks extends BaseValueBasic<Map<String, Set<String>>>
{
    public ValueBoneMarks(String id)
    {
        super(id, Map.of());
    }

    public Set<String> marked(String group)
    {
        return this.get().getOrDefault(group, Set.of());
    }

    public void toggle(String group, String bone)
    {
        if (group == null || bone == null || bone.isEmpty()) return;
        Map<String, Set<String>> next = new HashMap<>(this.get());
        Set<String> bones = new HashSet<>(this.marked(group));
        if (!bones.remove(bone)) bones.add(bone);
        if (bones.isEmpty()) next.remove(group);
        else next.put(group, Set.copyOf(bones));
        this.set(next);
    }

    @Override
    protected Map<String, Set<String>> copyValue(Map<String, Set<String>> value)
    {
        Map<String, Set<String>> copy = new HashMap<>();
        value.forEach((group, bones) -> copy.put(group, Set.copyOf(bones)));
        return Map.copyOf(copy);
    }

    @Override
    public void set(Map<String, Set<String>> value, int flag)
    {
        super.set(this.copyValue(value), flag);
    }

    @Override
    public BaseType toData()
    {
        MapType data = new MapType();
        this.get().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry ->
        {
            ListType bones = new ListType();
            entry.getValue().stream().sorted().forEach(bones::addString);
            data.put(entry.getKey(), bones);
        });
        return data;
    }

    @Override
    public void fromData(BaseType data)
    {
        Map<String, Set<String>> groups = new HashMap<>();
        if (data.isMap())
        {
            MapType map = data.asMap();
            for (String group : map.keys())
            {
                BaseType value = map.get(group);
                if (!value.isList()) continue;
                Set<String> bones = new HashSet<>();
                for (BaseType bone : value.asList())
                {
                    if (bone.isString() && !bone.asString().isEmpty()) bones.add(bone.asString());
                }
                if (!bones.isEmpty()) groups.put(group, bones);
            }
        }
        this.value = this.copyValue(groups);
    }
}
