package mchorse.bbs_mod.ui.utils.bones;

import mchorse.bbs_mod.ui.utils.TreeGuides;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * The bones of a mob as a tree of rows: the names of its skeleton hold the hierarchy ({@code parent.child}), so a name with a dot is the child of
 * the bone before the last dot when that bone exists. Each bone is its own row, as in the tree of a model; the children are only listed under it.
 */
public final class MobBoneTree
{
    private MobBoneTree()
    {}

    /**
     * Fills the rows of a list that was started with {@link UIBoneTreeList#beginCustomFill()}.
     *
     * @param idOf  the id of the row for a bone name (the name itself, or a target id)
     * @param shown receives the ids of the rows
     */
    public static void fill(UIBoneTreeList list, Collection<String> bones, UnaryOperator<String> idOf, Set<String> shown)
    {
        List<String> sorted = new ArrayList<>(bones);

        sorted.sort(String::compareTo);

        Set<String> known = new HashSet<>(sorted);
        List<String> roots = new ArrayList<>();

        for (String bone : sorted)
        {
            if (!known.contains(parentOf(bone)))
            {
                roots.add(bone);
            }
        }

        level(list, sorted, roots, idOf, 0, 0, shown);
    }

    private static void level(UIBoneTreeList list, List<String> sorted, List<String> level, UnaryOperator<String> idOf, int depth, int lines, Set<String> shown)
    {
        for (int i = 0; i < level.size(); i++)
        {
            String bone = level.get(i);
            boolean last = i == level.size() - 1;
            String id = idOf.apply(bone);
            List<String> children = new ArrayList<>();

            for (String other : sorted)
            {
                if (parentOf(other).equals(bone))
                {
                    children.add(other);
                }
            }

            list.addCustomRow(id, bone.substring(bone.lastIndexOf('.') + 1), depth, lines, last);
            shown.add(id);
            level(list, sorted, children, idOf, depth + 1, TreeGuides.childLines(lines, depth, last), shown);
        }
    }

    private static String parentOf(String bone)
    {
        int dot = bone.lastIndexOf('.');

        return dot < 0 ? "" : bone.substring(0, dot);
    }
}
