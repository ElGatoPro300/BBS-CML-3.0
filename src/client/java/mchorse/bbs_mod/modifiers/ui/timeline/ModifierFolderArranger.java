package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.folders.ModifierFolderEditor;
import mchorse.bbs_mod.modifiers.folders.ModifierFolderLayout.Row;
import mchorse.bbs_mod.modifiers.folders.ModifierFolders;
import mchorse.bbs_mod.modifiers.presets.ModifierFoldRoles;
import mchorse.bbs_mod.settings.values.ui.ValueEditorLayout;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIKeyframeDopeSheet;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Puts the folders in the rows the sheet builder made: the modifier groups, in evaluation order, become loose groups and
 * {@link ModifierFolderHeader}s that hold their members, and every nested body-part region does the same with its own folders and
 * stack. The regions stay where the builder put them (after the first {@code regionSlot} modifiers), outside the folders. Also finds the
 * row under the mouse and the heights of the modifier rows, which the drag of the modifiers reads. No state.
 */
final class ModifierFolderArranger
{
    private ModifierFolderArranger()
    {
    }

    /**
     * @param elements   what the builder made: one {@link ModifierTrackGroup} per modifier and the {@link ModifierRegionGroup}s
     * @param editor     the folders of the film side of the host
     * @param regionSlot how many modifiers come before the regions
     * @param regions    the folders of a region, by its prefix ({@code null} for none)
     * @param layout     where the fold of each folder is kept
     */
    static List<UIKeyframeElement> arrange(
        List<UIKeyframeElement> elements,
        ModifierFolderEditor editor,
        int regionSlot,
        Function<String, ModifierFolderEditor> regions,
        ValueEditorLayout layout
    )
    {
        Map<String, ModifierTrackGroup> groups = new HashMap<>();
        List<UIKeyframeElement> regionGroups = new ArrayList<>();

        for (UIKeyframeElement element : elements)
        {
            if (element instanceof ModifierTrackGroup group)
            {
                groups.put(group.instanceId, group);
            }
            else
            {
                regionGroups.add(element);
            }
        }

        for (UIKeyframeElement element : regionGroups)
        {
            if (element instanceof ModifierRegionGroup region)
            {
                ModifierFolderEditor inner = regions == null ? null : regions.apply(region.prefix);

                if (inner != null)
                {
                    Map<String, ModifierTrackGroup> nested = new HashMap<>();

                    for (UIKeyframeElement child : region.children)
                    {
                        if (child instanceof ModifierTrackGroup group)
                        {
                            nested.put(group.instanceId, group);
                        }
                    }

                    region.children = new ArrayList<>(units(inner.rows(), nested, inner, region.prefix, layout, new ArrayList<>()));
                }
            }
        }

        List<Integer> counts = new ArrayList<>();
        List<UIKeyframeElement> units = units(editor.rows(), groups, editor, "", layout, counts);
        List<UIKeyframeElement> result = new ArrayList<>();
        int seen = 0;
        boolean placed = regionGroups.isEmpty();

        if (!placed && regionSlot <= 0)
        {
            result.addAll(regionGroups);
            placed = true;
        }

        for (int i = 0; i < units.size(); i++)
        {
            result.add(units.get(i));
            seen += counts.get(i);

            if (!placed && seen >= regionSlot)
            {
                result.addAll(regionGroups);
                placed = true;
            }
        }

        if (!placed)
        {
            result.addAll(regionGroups);
        }

        return result;
    }

    /**
     * The loose groups and folder headers of the rows; {@code counts} gets, for each one, how many modifiers it stands for (also the
     * ones that have no group because they have no channels), so the regions can be placed after the right number of modifiers.
     */
    private static List<UIKeyframeElement> units(List<Row> rows, Map<String, ModifierTrackGroup> groups, ModifierFolderEditor editor, String prefix, ValueEditorLayout layout, List<Integer> counts)
    {
        List<UIKeyframeElement> units = new ArrayList<>();
        ModifierFolderHeader open = null;
        int held = 0;
        int pending = 0;

        for (Row row : rows)
        {
            if (row.header())
            {
                if (open != null)
                {
                    counts.add(held);
                }

                ModifierFolders.Folder folder = editor.folder(row.folder());

                open = new ModifierFolderHeader(
                    row.folder(),
                    prefix,
                    folder == null ? -1 : folder.color(),
                    folder != null && folder.locked(),
                    folder != null && folder.muted(),
                    layout != null && layout.isModifierTrackFolded(ModifiersConstants.modifierFolderFoldKey(prefix, row.folder()), prefix.isEmpty() ? ModifierFoldRoles.folderRole(row.folder()) : "", false)
                );
                held = pending;
                pending = 0;
                units.add(open);

                continue;
            }

            ModifierTrackGroup group = groups.get(row.modifier().instanceId.get());

            if (row.folder().isEmpty())
            {
                if (open != null)
                {
                    counts.add(held);
                    open = null;
                }

                if (group == null)
                {
                    pending += 1;
                }
                else
                {
                    units.add(group);
                    counts.add(1 + pending);
                    pending = 0;
                }

                continue;
            }

            held += 1;

            if (open != null && group != null)
            {
                open.add(group);
            }
        }

        if (open != null)
        {
            counts.add(held);
        }
        else if (pending > 0 && !counts.isEmpty())
        {
            counts.set(counts.size() - 1, counts.get(counts.size() - 1) + pending);
        }

        return units;
    }

    /** The row under a mouse y: a modifier row, a folder header or a region header; {@code null} below the rows. */
    static UIKeyframeElement elementAt(UIKeyframeDopeSheet sheet, int mouseY)
    {
        int[] y = {sheet.getDopeSheetY()};

        return find(sheet, sheet.getElements(), mouseY, y);
    }

    private static UIKeyframeElement find(UIKeyframeDopeSheet sheet, List<UIKeyframeElement> elements, int mouseY, int[] y)
    {
        int header = (int) sheet.getTrackHeight();

        for (UIKeyframeElement element : elements)
        {
            if (!(element instanceof UIKeyframeGroup group))
            {
                int height = sheet.measureElementHeight(element);

                if (mouseY >= y[0] && mouseY < y[0] + height)
                {
                    return element;
                }

                y[0] += height;

                continue;
            }

            if (mouseY >= y[0] && mouseY < y[0] + header)
            {
                return element;
            }

            y[0] += header;

            UIKeyframeElement inside = find(sheet, group.getVisibleChildren(), mouseY, y);

            if (inside != null)
            {
                return inside;
            }
        }

        return null;
    }

    /**
     * What decides a rebuild of the rows: the folders and where each modifier is. Part of the fingerprint of the timeline, so a folder
     * edit (also an undo) shows at once.
     */
    static String fingerprint(ModifierFolderEditor editor, List<ModifierFolderEditor> regions)
    {
        StringBuilder text = new StringBuilder();

        append(text, editor);

        for (ModifierFolderEditor region : regions)
        {
            text.append('|');
            append(text, region);
        }

        return text.toString();
    }

    private static void append(StringBuilder text, ModifierFolderEditor editor)
    {
        if (editor == null)
        {
            return;
        }

        for (Row row : editor.rows())
        {
            if (row.header())
            {
                ModifierFolders.Folder folder = editor.folder(row.folder());

                text.append('[').append(row.folder()).append(':').append(folder == null ? -1 : folder.color()).append(folder != null && folder.locked() ? 'L' : 'U');
            }
            else
            {
                text.append(row.folder()).append('/').append(row.modifier().instanceId.get());
            }

            text.append(';');
        }
    }

    /**
     * The heights of the modifier rows in evaluation order, as the drag of the modifiers reads them: the header row of a folder is folded
     * into the next modifier row, and the modifiers of a folded folder count with height 0.
     */
    static List<Integer> modifierHeights(List<UIKeyframeElement> elements, UIKeyframeDopeSheet sheet)
    {
        List<Integer> heights = new ArrayList<>();
        int pending = 0;

        for (UIKeyframeElement element : elements)
        {
            if (element instanceof ModifierRegionGroup)
            {
                pending += sheet.measureElementHeight(element);

                continue;
            }

            if (element instanceof ModifierFolderHeader folder)
            {
                int children = 0;

                for (UIKeyframeElement child : folder.getVisibleChildren())
                {
                    children += sheet.measureElementHeight(child);
                }

                pending += sheet.measureElementHeight(folder) - children;

                for (UIKeyframeElement child : folder.children)
                {
                    heights.add((folder.collapsed ? 0 : sheet.measureElementHeight(child)) + pending);
                    pending = 0;
                }

                continue;
            }

            heights.add(sheet.measureElementHeight(element) + pending);
            pending = 0;
        }

        if (pending > 0)
        {
            if (heights.isEmpty())
            {
                heights.add(pending);
            }
            else
            {
                heights.set(heights.size() - 1, heights.get(heights.size() - 1) + pending);
            }
        }

        return heights;
    }
}
