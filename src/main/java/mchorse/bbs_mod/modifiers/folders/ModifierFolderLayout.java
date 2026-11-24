package mchorse.bbs_mod.modifiers.folders;

import mchorse.bbs_mod.modifiers.model.Modifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The rows of the modifiers timeline with folders, from the modifiers in evaluation order and the folders of the sides. A folder is a
 * contiguous stretch of the order: it sits where its first modifier is and gathers the others after it (data that left a folder split
 * heals here). A folder with no modifier is placed by its anchors, before the modifier it names or else after the one it names, or at
 * the end. Zero-UI.
 */
public final class ModifierFolderLayout
{
    /** A row: the header of a folder ({@code modifier} null) or a modifier, loose ({@code folder} empty) or in a folder. */
    public record Row(String folder, Modifier modifier)
    {
        public boolean header()
        {
            return this.modifier == null;
        }
    }

    private ModifierFolderLayout()
    {
    }

    /**
     * @param order   the modifiers in evaluation order
     * @param folders the folders of the sides, merged ({@link ModifierFolders#merge})
     */
    public static List<Row> rows(List<Modifier> order, List<ModifierFolders.Folder> folders)
    {
        Map<String, List<Modifier>> members = new LinkedHashMap<>();

        for (Modifier modifier : order)
        {
            String group = modifier.group.get();

            if (!group.isEmpty())
            {
                members.computeIfAbsent(group, (key) -> new ArrayList<>()).add(modifier);
            }
        }

        List<Row> rows = new ArrayList<>();
        List<String> emitted = new ArrayList<>();

        for (Modifier modifier : order)
        {
            String group = modifier.group.get();

            if (group.isEmpty())
            {
                rows.add(new Row("", modifier));
            }
            else if (!emitted.contains(group))
            {
                emitted.add(group);
                rows.add(new Row(group, null));

                for (Modifier member : members.get(group))
                {
                    rows.add(new Row(group, member));
                }
            }
        }

        return insertEmpty(rows, folders, members);
    }

    /** Puts the folders with no modifier in the rows, each at the place its anchors say. */
    private static List<Row> insertEmpty(List<Row> rows, List<ModifierFolders.Folder> folders, Map<String, List<Modifier>> members)
    {
        List<int[]> places = new ArrayList<>();
        List<ModifierFolders.Folder> empty = new ArrayList<>();

        for (ModifierFolders.Folder folder : folders)
        {
            if (!members.containsKey(folder.name()))
            {
                int before = rowStart(rows, folder.runsBefore());
                int after = before >= 0 ? -1 : rowEnd(rows, folder.runsAfter());

                places.add(new int[] {before >= 0 ? before : after >= 0 ? after : rows.size(), empty.size()});
                empty.add(folder);
            }
        }

        places.sort(Comparator.<int[]>comparingInt((place) -> place[0]).thenComparingInt((place) -> place[1]));

        List<Row> result = new ArrayList<>();
        int next = 0;

        for (int i = 0; i <= rows.size(); i++)
        {
            while (next < places.size() && places.get(next)[0] == i)
            {
                result.add(new Row(empty.get(places.get(next)[1]).name(), null));
                next += 1;
            }

            if (i < rows.size())
            {
                result.add(rows.get(i));
            }
        }

        return result;
    }

    /** Index of the first row of the loose modifier or of the folder that holds the modifier, or -1. */
    private static int rowStart(List<Row> rows, String instanceId)
    {
        int index = indexOf(rows, instanceId);

        if (index < 0)
        {
            return -1;
        }

        String folder = rows.get(index).folder();

        while (!folder.isEmpty() && index > 0 && rows.get(index - 1).folder().equals(folder))
        {
            index -= 1;
        }

        return index;
    }

    /** Index after the last row of the loose modifier or of the folder that holds the modifier, or -1. */
    private static int rowEnd(List<Row> rows, String instanceId)
    {
        int index = indexOf(rows, instanceId);

        if (index < 0)
        {
            return -1;
        }

        String folder = rows.get(index).folder();

        while (!folder.isEmpty() && index + 1 < rows.size() && rows.get(index + 1).folder().equals(folder))
        {
            index += 1;
        }

        return index + 1;
    }

    private static int indexOf(List<Row> rows, String instanceId)
    {
        if (instanceId == null || instanceId.isEmpty())
        {
            return -1;
        }

        for (int i = 0; i < rows.size(); i++)
        {
            Modifier modifier = rows.get(i).modifier();

            if (modifier != null && modifier.instanceId.get().equals(instanceId))
            {
                return i;
            }
        }

        return -1;
    }
}
