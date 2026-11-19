package mchorse.bbs_mod.collab.behaviors;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.Comparator;

/**
 * Sorting orders available in the Server Behaviors panel.
 */
public enum BehaviorSort
{
    TIME(Icons.TIME, UIKeys.COLLAB_BEHAVIORS_SORT_TIME, (a, b) -> Long.compare(b.time, a.time)),
    BEHAVIOR(Icons.LIST, UIKeys.COLLAB_BEHAVIORS_SORT_BEHAVIOR, (a, b) ->
    {
        int order = Integer.compare(typeRank(a.type), typeRank(b.type));

        if (order != 0)
        {
            return order;
        }

        return Long.compare(a.time, b.time);
    });

    public final Icon icon;
    public final IKey label;
    public final Comparator<BehaviorEntry> comparator;

    private static int typeRank(int type)
    {
        if (type == BehaviorType.DOWNLOAD.id)
        {
            return 0;
        }

        if (type == BehaviorType.EDIT.id)
        {
            return 1;
        }

        if (type == BehaviorType.UPLOAD.id)
        {
            return 2;
        }

        return 3;
    }

    BehaviorSort(Icon icon, IKey label, Comparator<BehaviorEntry> comparator)
    {
        this.icon = icon;
        this.label = label;
        this.comparator = comparator;
    }
}
