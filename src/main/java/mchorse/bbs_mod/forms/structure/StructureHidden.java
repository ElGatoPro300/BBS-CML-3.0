package mchorse.bbs_mod.forms.structure;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

/** The places of a structure that are not drawn, as the text that its form saves: {@code x,y,z;x,y,z}. */
public final class StructureHidden
{
    /** A place, in blocks from the corner of the structure. */
    public record Cell(int x, int y, int z)
    {
        @Override
        public String toString()
        {
            return this.x + "," + this.y + "," + this.z;
        }
    }

    private StructureHidden()
    {}

    /** What is not a place is left out. */
    public static Set<Cell> parse(String text)
    {
        Set<Cell> cells = new LinkedHashSet<>();

        if (text == null || text.isBlank())
        {
            return cells;
        }

        for (String cell : text.split(";"))
        {
            String[] axes = cell.trim().split(",");

            if (axes.length != 3)
            {
                continue;
            }

            try
            {
                cells.add(new Cell(Integer.parseInt(axes[0].trim()), Integer.parseInt(axes[1].trim()), Integer.parseInt(axes[2].trim())));
            }
            catch (NumberFormatException ignored)
            {}
        }

        return cells;
    }

    public static String format(Collection<Cell> cells)
    {
        return cells.stream().map(Cell::toString).collect(Collectors.joining(";"));
    }
}
