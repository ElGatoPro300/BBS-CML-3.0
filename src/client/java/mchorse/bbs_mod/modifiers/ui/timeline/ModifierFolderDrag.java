package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.film.variables.VariableDropZones;
import mchorse.bbs_mod.film.variables.VariableDropZones.Kind;
import mchorse.bbs_mod.film.variables.VariableDropZones.Row;
import mchorse.bbs_mod.film.variables.VariableDropZones.Zone;
import mchorse.bbs_mod.modifiers.folders.ModifierFolderEditor;
import mchorse.bbs_mod.modifiers.folders.ModifierFolderLayout;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIDropZoneOverlay;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIKeyframeDopeSheet;
import mchorse.bbs_mod.ui.utils.Area;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The drag of a modifier or of a folder in the modifiers timeline when it has folders: from the mouse it finds where the row would land
 * ({@link VariableDropZones}, the same zones as the variables timeline), draws it, and on release writes it through
 * {@link ModifierFolderEditor} (one undo step). A modifier moves with all its inner tracks, a row of a nested body-part region only
 * lands in that region, and a locked modifier or folder does not start a drag. The places of the rows come from the dope sheet's own
 * geometry.
 */
final class ModifierFolderDrag
{
    /** How far from the left edge of the timeline the mouse must be to count as indented (inside a folder). */
    private static final int INDENT_X = 28;

    private final ModifierTimelineHost host;
    private final Supplier<ModifierTrackListModel> model;
    private final Supplier<UIKeyframes> view;

    private Modifier modifier;
    private ModifierFolderHeader folder;
    private ModifierFolderEditor editor;
    private String region = "";
    private Zone zone;

    ModifierFolderDrag(ModifierTimelineHost host, Supplier<ModifierTrackListModel> model, Supplier<UIKeyframes> view)
    {
        this.host = host;
        this.model = model;
        this.view = view;
    }

    /** Whether this timeline has folders (the Clip workspace has none). */
    boolean enabled()
    {
        ModifierTrackListModel trackModel = this.model.get();

        return trackModel != null && ModifierFolderEditors.root(this.host, trackModel) != null;
    }

    boolean isDragging()
    {
        return this.modifier != null || this.folder != null;
    }

    /** Starts the drag of a modifier group or a folder header; {@code false} when it is locked or has no editor. */
    boolean begin(UIKeyframeElement element)
    {
        ModifierTrackListModel trackModel = this.model.get();

        this.clear();

        if (trackModel == null)
        {
            return false;
        }

        if (element instanceof ModifierTrackGroup group)
        {
            Modifier found = trackModel.findModifier(group.instanceId);

            if (found == null || found.locked.get())
            {
                return false;
            }

            this.modifier = found;
            this.region = trackModel.regionPrefixOf(group.instanceId);
            this.editor = ModifierFolderEditors.of(this.host, trackModel, group.instanceId);
        }
        else if (element instanceof ModifierFolderHeader header && !header.locked)
        {
            this.folder = header;
            this.region = header.prefix;
            this.editor = header.prefix.isEmpty() ? ModifierFolderEditors.root(this.host, trackModel) : ModifierFolderEditors.region(trackModel, header.prefix);
        }

        if (this.editor == null)
        {
            this.clear();
        }

        return this.isDragging();
    }

    void move(UIContext context)
    {
        UIKeyframes keyframes = this.view.get();

        this.zone = null;

        if (!this.isDragging() || keyframes == null || !keyframes.area.isInside(context))
        {
            return;
        }

        boolean indented = context.mouseX >= keyframes.area.x + INDENT_X;

        this.zone = VariableDropZones.at(this.rows(keyframes.getDopeSheet()), context.mouseY, indented, this.folder != null);
    }

    /**
     * Ends the drag.
     *
     * @param guard runs the write as one undo step ({@code host.editForm})
     * @return whether the order or a folder changed
     */
    boolean end(Consumer<Runnable> guard)
    {
        Zone landed = this.zone;
        Modifier moved = this.modifier;
        ModifierFolderHeader movedFolder = this.folder;
        ModifierFolderEditor target = this.editor;

        this.clear();

        if (landed == null || target == null)
        {
            return false;
        }

        boolean[] changed = {false};

        guard.accept(() -> changed[0] = moved != null
            ? target.moveModifier(moved, landed.group(), landed.gap())
            : target.moveFolder(movedFolder.name, landed.gap()));

        return changed[0];
    }

    void renderOverlay(UIContext context, Area area, double trackHeight)
    {
        UIDropZoneOverlay.render(context, area, this.zone, trackHeight, this.region.isEmpty() ? 0 : 1);
    }

    private void clear()
    {
        this.modifier = null;
        this.folder = null;
        this.editor = null;
        this.region = "";
        this.zone = null;
    }

    /* Rows */

    /** The rows of the container being dragged in (the film or one region), with the places the dope sheet gives them. */
    private List<Row> rows(UIKeyframeDopeSheet sheet)
    {
        Map<String, int[]> places = new HashMap<>();
        Map<String, ModifierFolderHeader> headers = new HashMap<>();
        Map<String, Integer> headerY = new HashMap<>();

        this.geometry(sheet.getElements(), sheet, new int[] {sheet.getDopeSheetY()}, places, headers, headerY);

        List<ModifierFolderLayout.Row> layout = this.editor.rows();
        Map<String, Integer> members = new HashMap<>();

        for (ModifierFolderLayout.Row row : layout)
        {
            if (!row.header() && !row.folder().isEmpty())
            {
                members.merge(row.folder(), 1, Integer::sum);
            }
        }

        int header = (int) sheet.getTrackHeight();
        List<Row> rows = new ArrayList<>();

        for (ModifierFolderLayout.Row row : layout)
        {
            if (row.header())
            {
                ModifierFolderHeader element = headers.get(row.folder());
                boolean shown = element != null;

                rows.add(new Row(Kind.GROUP, row.folder(), shown ? headerY.get(row.folder()) : 0, shown ? header : 0, members.getOrDefault(row.folder(), 0), shown && !element.collapsed));

                continue;
            }

            int[] place = places.get(row.modifier().instanceId.get());
            boolean inFolder = !row.folder().isEmpty();

            /* A modifier with no group (no channels) or folded away is no row on screen: it counts as a row with no height */
            rows.add(new Row(inFolder ? Kind.GROUP_TRACK : Kind.ROOT_TRACK, row.folder(), place == null ? 0 : place[0], place == null ? 0 : place[1], 0, false));
        }

        return this.placeEmpty(rows);
    }

    /** The rows with no height sit where the rows around them end, so the first and the last rows are the ones on screen. */
    private List<Row> placeEmpty(List<Row> rows)
    {
        int first = 0;

        while (first < rows.size() && rows.get(first).height() == 0)
        {
            first += 1;
        }

        if (first >= rows.size())
        {
            return rows;
        }

        List<Row> result = new ArrayList<>();
        int end = rows.get(first).y();

        for (Row row : rows)
        {
            if (row.height() > 0)
            {
                end = row.y() + row.height();
                result.add(row);
            }
            else
            {
                result.add(new Row(row.kind(), row.group(), end, 0, row.children(), row.open()));
            }
        }

        return result;
    }

    /** Walks the dope sheet in the order it draws, noting where each modifier group and folder header of this container is. */
    private void geometry(
        List<UIKeyframeElement> elements,
        UIKeyframeDopeSheet sheet,
        int[] y,
        Map<String, int[]> places,
        Map<String, ModifierFolderHeader> headers,
        Map<String, Integer> headerY
    )
    {
        int header = (int) sheet.getTrackHeight();

        for (UIKeyframeElement element : elements)
        {
            if (element instanceof ModifierTrackGroup group)
            {
                int height = sheet.measureElementHeight(group);

                places.put(group.instanceId, new int[] {y[0], height});
                y[0] += height;
            }
            else if (element instanceof ModifierFolderHeader folderHeader)
            {
                /* Only the folders of the container being dragged in */
                if (folderHeader.prefix.equals(this.region))
                {
                    headers.put(folderHeader.name, folderHeader);
                    headerY.put(folderHeader.name, y[0]);
                }

                y[0] += header;
                this.geometry(folderHeader.getVisibleChildren(), sheet, y, places, headers, headerY);
            }
            else if (element instanceof UIKeyframeGroup group)
            {
                y[0] += header;
                this.geometry(group.getVisibleChildren(), sheet, y, places, headers, headerY);
            }
            else
            {
                y[0] += sheet.measureElementHeight(element);
            }
        }
    }
}
