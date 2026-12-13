package mchorse.bbs_mod.film.groups;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.utils.NaturalOrderComparator;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Pure domain migration converting legacy 3.0 single-level replay categories
 * ({@link Film#replayCategoryNames}, {@link Film#replayCategoryColors}, {@link Replay#category})
 * into unified replay groups ({@link Replay#isGroup}, {@link Replay#group}, {@link Replay#groupColor}).
 */
public final class ReplayCategoryMigration
{
    private ReplayCategoryMigration()
    {}

    /**
     * Migrates any legacy category folders in {@code film} into unified groups in-place.
     *
     * @return {@code true} if any category data was migrated
     */
    public static boolean migrate(Film film)
    {
        if (film == null)
        {
            return false;
        }

        TreeSet<String> categories = collectCategories(film);

        if (categories.isEmpty())
        {
            return false;
        }

        List<Replay> list = film.replays.getList();
        GroupTree tree = ReplayGroups.tree(list);
        List<Replay> original = new ArrayList<>(list);
        int insertCursor = 0;

        for (String cat : categories)
        {
            List<Integer> topMembers = new ArrayList<>();

            for (int i = 0; i < original.size(); i++)
            {
                if (tree.parentOf(i) == -1 && cat.equals(Replay.normalizeCategory(original.get(i).category.get())))
                {
                    topMembers.add(i);
                }
            }

            Replay group = film.replays.addReplay();

            group.isGroup.set(true);
            group.ensureUid();
            group.label.set(cat);

            Integer customColor = film.replayCategoryColors.getColor(cat);

            if (customColor != null)
            {
                group.groupColor.set((customColor & 0x00FFFFFF) | Colors.A100);
            }

            String groupUid = group.uid.get();
            Set<Integer> affected = new HashSet<>();

            for (int top : topMembers)
            {
                affected.add(top);
                affected.addAll(tree.descendantsOf(top));
            }

            for (int idx : affected)
            {
                Replay member = original.get(idx);
                String existing = member.group.get();

                member.group.set(existing.isEmpty() ? groupUid : GroupPaths.child(groupUid, existing));
            }

            int currentIndex = list.indexOf(group);
            int targetIndex = topMembers.isEmpty() ? insertCursor : list.indexOf(original.get(topMembers.get(0)));

            if (targetIndex >= 0 && targetIndex < currentIndex)
            {
                film.replays.move(currentIndex, targetIndex);
            }

            insertCursor += 1;
        }

        for (Replay replay : list)
        {
            if (!replay.category.get().isEmpty())
            {
                replay.category.set("");
            }
        }

        film.replayCategoryNames.set(Set.of());

        for (String cat : categories)
        {
            film.replayCategoryColors.removeColor(cat);
        }

        return true;
    }

    private static TreeSet<String> collectCategories(Film film)
    {
        TreeSet<String> categories = new TreeSet<>((a, b) -> NaturalOrderComparator.compare(true, a, b));

        for (String name : film.replayCategoryNames.get())
        {
            String normalized = Replay.normalizeCategory(name);

            if (!normalized.isEmpty())
            {
                categories.add(normalized);
            }
        }

        for (Replay replay : film.replays.getList())
        {
            String normalized = Replay.normalizeCategory(replay.category.get());

            if (!normalized.isEmpty())
            {
                categories.add(normalized);
            }
        }

        return categories;
    }
}
