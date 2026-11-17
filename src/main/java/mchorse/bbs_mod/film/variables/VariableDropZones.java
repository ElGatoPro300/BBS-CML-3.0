package mchorse.bbs_mod.film.variables;

import java.util.List;

/**
 * Where a dragged row of the variables timeline would land, from the mouse: the rows on screen and a mouse y give a line (between two
 * rows, indented as the container it is in) or, over the middle of a group, "into that group". Pure arithmetic, no UI: the panel gives
 * the rows with their places and draws what comes back. Zero-UI.
 *
 * <p>Over a track of the root or of a group the upper half is the line before it and the lower half the line after it. Over a group
 * row a track has three zones (upper quarter: before the group; middle: into the group; lower quarter: after its header), a group
 * only two halves of its whole block (header and tracks), as a group never goes inside another one. Under the last track of an open group the line is inside the group when
 * the mouse is indented and after the group when it is not.</p>
 */
public final class VariableDropZones
{
    /** What a row of the timeline is. */
    public enum Kind
    {
        /** A track with no group. */
        ROOT_TRACK,
        /** A group row; its tracks follow it while it is open. */
        GROUP,
        /** A track inside a group. */
        GROUP_TRACK
    }

    /**
     * One row on screen.
     *
     * @param group    the group of the row ({@code ""} for a track of the root)
     * @param y        top of the row
     * @param height   height of the row
     * @param children for a group, how many tracks it has (shown or not)
     * @param open     for a group, whether its tracks are shown
     */
    public record Row(Kind kind, String group, int y, int height, int children, boolean open)
    {
    }

    /**
     * A place to drop.
     *
     * @param group     the container: {@code ""} for the root or the name of a group
     * @param gap       the line before the row {@code gap} of the container (the number of rows is the end)
     * @param lineY     where the line is drawn (a y between two rows)
     * @param depth     0 for the root, 1 inside a group
     * @param highlight the group row to mark when the drop is "into the group", or -1 for a line
     */
    public record Zone(String group, int gap, int lineY, int depth, int highlight)
    {
        public boolean into()
        {
            return this.highlight >= 0;
        }
    }

    private VariableDropZones()
    {
    }

    /**
     * @param rows          the rows on screen, top to bottom
     * @param mouseY        the mouse y
     * @param indented      whether the mouse is in the indented part of the rows
     * @param draggingGroup whether the dragged row is a group (which has no "into")
     * @return the zone under the mouse, or {@code null} when there are no rows
     */
    public static Zone at(List<Row> rows, int mouseY, boolean indented, boolean draggingGroup)
    {
        if (rows.isEmpty())
        {
            return null;
        }

        Row first = rows.get(0);
        Row last = rows.get(rows.size() - 1);

        if (mouseY < first.y())
        {
            return new Zone("", 0, first.y(), 0, -1);
        }

        if (mouseY >= last.y() + last.height())
        {
            return new Zone("", rootRows(rows), last.y() + last.height(), 0, -1);
        }

        for (int i = 0; i < rows.size(); i++)
        {
            Row row = rows.get(i);

            if (mouseY >= row.y() && mouseY < row.y() + row.height())
            {
                double fraction = (mouseY - row.y()) / (double) row.height();

                switch (row.kind())
                {
                    case ROOT_TRACK:
                        return fraction < 0.5D ? new Zone("", rootGap(rows, i), row.y(), 0, -1) : new Zone("", rootGap(rows, i) + 1, row.y() + row.height(), 0, -1);
                    case GROUP:
                        return group(rows, i, mouseY, fraction, indented, draggingGroup);
                    default:
                        return groupTrack(rows, i, mouseY, fraction, indented, draggingGroup);
                }
            }
        }

        return null;
    }

    private static Zone group(List<Row> rows, int index, int mouseY, double fraction, boolean indented, boolean draggingGroup)
    {
        Row row = rows.get(index);
        int gap = rootGap(rows, index);

        if (draggingGroup)
        {
            /* A group is one block (its header and its tracks): the upper half of the block is before it, the lower half after it,
             * wherever in the block the mouse is, so the line does not jump from row to row */
            int bottom = end(rows, index, index);

            return mouseY < (row.y() + bottom) / 2D ? new Zone("", gap, row.y(), 0, -1) : new Zone("", gap + 1, bottom, 0, -1);
        }

        if (fraction < 0.25D)
        {
            return new Zone("", gap, row.y(), 0, -1);
        }

        if (fraction < 0.75D)
        {
            return new Zone(row.group(), row.children(), row.y(), 1, index);
        }

        boolean shown = row.open() && index + 1 < rows.size() && rows.get(index + 1).kind() == Kind.GROUP_TRACK;

        if (shown || row.open() && row.children() == 0 && indented)
        {
            return new Zone(row.group(), 0, row.y() + row.height(), 1, -1);
        }

        return new Zone("", gap + 1, row.y() + row.height(), 0, -1);
    }

    private static Zone groupTrack(List<Row> rows, int index, int mouseY, double fraction, boolean indented, boolean draggingGroup)
    {
        Row row = rows.get(index);
        int header = headerOf(rows, index);
        int child = index - header - 1;
        boolean lastChild = index + 1 >= rows.size() || rows.get(index + 1).kind() != Kind.GROUP_TRACK;

        if (draggingGroup)
        {
            int gap = rootGap(rows, header);
            int top = rows.get(header).y();
            int bottom = end(rows, header, index);

            return mouseY < (top + bottom) / 2D ? new Zone("", gap, top, 0, -1) : new Zone("", gap + 1, bottom, 0, -1);
        }

        if (fraction < 0.5D)
        {
            return new Zone(row.group(), child, row.y(), 1, -1);
        }

        if (lastChild && !indented)
        {
            return new Zone("", rootGap(rows, header) + 1, row.y() + row.height(), 0, -1);
        }

        return new Zone(row.group(), child + 1, row.y() + row.height(), 1, -1);
    }

    /** The number of rows of the root on screen: the tracks with no group and the groups. */
    private static int rootRows(List<Row> rows)
    {
        int count = 0;

        for (Row row : rows)
        {
            if (row.kind() != Kind.GROUP_TRACK)
            {
                count += 1;
            }
        }

        return count;
    }

    /** The place of a row among the rows of the root (a group counts as one row, its tracks do not count). */
    private static int rootGap(List<Row> rows, int index)
    {
        int count = 0;

        for (int i = 0; i < index; i++)
        {
            if (rows.get(i).kind() != Kind.GROUP_TRACK)
            {
                count += 1;
            }
        }

        return count;
    }

    private static int headerOf(List<Row> rows, int index)
    {
        int i = index;

        while (i > 0 && rows.get(i).kind() == Kind.GROUP_TRACK)
        {
            i -= 1;
        }

        return i;
    }

    /** The bottom of a group with the shown tracks that follow its header, from the header row to a given row. */
    private static int end(List<Row> rows, int header, int upTo)
    {
        int bottom = rows.get(header).y() + rows.get(header).height();

        for (int i = header + 1; i < rows.size() && rows.get(i).kind() == Kind.GROUP_TRACK; i++)
        {
            bottom = rows.get(i).y() + rows.get(i).height();
        }

        return Math.max(bottom, rows.get(upTo).y() + rows.get(upTo).height());
    }
}
