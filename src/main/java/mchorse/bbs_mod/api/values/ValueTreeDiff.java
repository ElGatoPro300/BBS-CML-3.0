package mchorse.bbs_mod.api.values;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueGroup;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Finds the smallest values of a live tree that have to change for it to become an edited copy, so an edit of one
 * keyframe channel does not replace (nor send) the whole document.
 */
public final class ValueTreeDiff
{
    /**
     * @param live the tree that will be changed
     * @param baseline a copy of it from before the edit, loaded the same way as the edited one
     * @param edited the copy with the edit
     */
    public static List<Change> collect(BaseValue live, BaseValue baseline, BaseValue edited)
    {
        List<Change> changes = new ArrayList<>();

        collect(live, baseline, edited, changes);

        return changes;
    }

    private static void collect(BaseValue live, BaseValue baseline, BaseValue edited, List<Change> changes)
    {
        BaseType before = baseline.toData();
        BaseType after = edited.toData();

        if (Objects.equals(before, after))
        {
            return;
        }

        int size = changes.size();

        if (live instanceof BaseValueGroup liveGroup && baseline instanceof BaseValueGroup baselineGroup
            && edited instanceof BaseValueGroup editedGroup && canDescend(liveGroup, baselineGroup, editedGroup, before, after))
        {
            List<BaseValue> liveChildren = liveGroup.getAll();
            List<BaseValue> baselineChildren = baselineGroup.getAll();
            List<BaseValue> editedChildren = editedGroup.getAll();

            for (int i = 0; i < liveChildren.size(); i++)
            {
                collect(liveChildren.get(i), baselineChildren.get(i), editedChildren.get(i), changes);
            }
        }

        if (changes.size() == size)
        {
            changes.add(new Change(live, after == null ? null : after.copy()));
        }
    }

    /** Whether the difference lies in the children alone, and each of them can be found again by its path */
    private static boolean canDescend(BaseValueGroup live, BaseValueGroup baseline, BaseValueGroup edited, BaseType before, BaseType after)
    {
        List<BaseValue> liveChildren = live.getAll();
        List<BaseValue> baselineChildren = baseline.getAll();
        List<BaseValue> editedChildren = edited.getAll();
        int size = liveChildren.size();

        if (size == 0 || size != baselineChildren.size() || size != editedChildren.size() || before == null || after == null)
        {
            return false;
        }

        for (int i = 0; i < size; i++)
        {
            BaseValue child = liveChildren.get(i);
            String id = child.getId();

            /* Another type at the same place (a clip replaced by one of another kind) cannot be loaded into the value that is there */
            if (live.get(id) != child || !id.equals(baselineChildren.get(i).getId()) || !id.equals(editedChildren.get(i).getId())
                || child.getClass() != baselineChildren.get(i).getClass() || child.getClass() != editedChildren.get(i).getClass())
            {
                return false;
            }
        }

        if (before.isList() && after.isList())
        {
            return before.asList().size() == size && after.asList().size() == size;
        }

        return before.isMap() && after.isMap()
            && getOwnData(before.asMap(), liveChildren).equals(getOwnData(after.asMap(), liveChildren));
    }

    /** What a group writes besides its children */
    private static MapType getOwnData(MapType data, List<BaseValue> children)
    {
        MapType own = new MapType();

        for (String key : data.keys())
        {
            own.put(key, data.get(key));
        }

        for (BaseValue child : children)
        {
            own.remove(child.getId());
        }

        return own;
    }

    private ValueTreeDiff()
    {}

    /** A value of the live tree and the data it has to take, null for an optional value that became empty */
    public record Change(BaseValue target, BaseType data)
    {}
}
