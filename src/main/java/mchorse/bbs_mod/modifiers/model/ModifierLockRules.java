package mchorse.bbs_mod.modifiers.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Rules of the padlock of a modifier ({@link Modifier#locked}): a locked
 * modifier cannot be moved, and no modifier can end up between two locked
 * ones. Moving an unlocked modifier around locked ones is fine, and so is
 * adding one at the end of a stack. Zero-UI.
 */
public final class ModifierLockRules
{
    private ModifierLockRules()
    {
    }

    /**
     * @param list the modifiers in order
     * @param from index of the moved modifier
     * @param to   index it will have after the move
     */
    public static boolean allowsMove(List<? extends Modifier> list, int from, int to)
    {
        if (from == to || from < 0 || from >= list.size())
        {
            return true;
        }

        Modifier moved = list.get(from);

        if (moved.locked.get())
        {
            return false;
        }

        List<Modifier> after = new ArrayList<>(list);

        after.remove(from);
        after.add(Math.max(0, Math.min(after.size(), to)), moved);

        int at = after.indexOf(moved);
        boolean before = at > 0 && after.get(at - 1).locked.get();
        boolean next = at < after.size() - 1 && after.get(at + 1).locked.get();

        return !(before && next);
    }
}
