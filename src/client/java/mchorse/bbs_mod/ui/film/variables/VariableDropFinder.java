package mchorse.bbs_mod.ui.film.variables;

import mchorse.bbs_mod.film.variables.VariableDropZones;
import mchorse.bbs_mod.film.variables.VariableDropZones.Kind;
import mchorse.bbs_mod.film.variables.VariableDropZones.Row;
import mchorse.bbs_mod.film.variables.VariableDropZones.Zone;
import mchorse.bbs_mod.film.variables.VariableTracks;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIKeyframeDopeSheet;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Finds where a dragged row of the variables timeline would land: reads the rows the dope sheet shows (their places come from the
 * dope sheet's own geometry, as the click tests do) and asks {@link VariableDropZones} for the zone under the mouse.
 */
final class VariableDropFinder
{
    /** How far from the left edge of the timeline the mouse must be to count as indented (inside a group). */
    static final int INDENT_X = 28;

    private final Supplier<VariableTracks> store;
    private final Supplier<UIKeyframes> view;

    VariableDropFinder(Supplier<VariableTracks> store, Supplier<UIKeyframes> view)
    {
        this.store = store;
        this.view = view;
    }

    /**
     * @return the zone under the mouse, or {@code null} when the mouse is outside the timeline or there is nothing to drop on
     */
    Zone at(UIContext context, boolean draggingGroup)
    {
        VariableTracks tracks = this.store.get();
        UIKeyframes keyframes = this.view.get();

        if (tracks == null || keyframes == null || !keyframes.area.isInside(context))
        {
            return null;
        }

        boolean indented = context.mouseX >= keyframes.area.x + INDENT_X;

        return VariableDropZones.at(this.rows(tracks, keyframes.getDopeSheet()), context.mouseY, indented, draggingGroup);
    }

    private List<Row> rows(VariableTracks tracks, UIKeyframeDopeSheet sheet)
    {
        List<Row> rows = new ArrayList<>();
        int height = (int) sheet.getTrackHeight();
        int y = sheet.getDopeSheetY();

        for (UIKeyframeElement element : sheet.getElements())
        {
            if (element instanceof VariableGroupHeader header)
            {
                rows.add(new Row(Kind.GROUP, header.name, y, height, tracks.groupTracks(header.name).size(), !header.collapsed));
                y += height;

                for (UIKeyframeElement child : header.getVisibleChildren())
                {
                    rows.add(new Row(Kind.GROUP_TRACK, header.name, y, height, 0, false));
                    y += height;
                }
            }
            else
            {
                rows.add(new Row(Kind.ROOT_TRACK, "", y, height, 0, false));
                y += height;
            }
        }

        return rows;
    }
}
