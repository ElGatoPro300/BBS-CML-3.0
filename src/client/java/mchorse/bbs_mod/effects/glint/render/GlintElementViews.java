package mchorse.bbs_mod.effects.glint.render;

import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * What the glints of a form do on each of its elements, by render layer: the base form (layer 0) and the shells of the outline
 * (Geometry), each of which belongs to the layers of its modifier. A draw that knows which element it draws asks for the view of the
 * glints that reach it instead of reading the whole table.
 *
 * When every glint reaches every element (the default, since both are in layer 0), the views are the table itself and {@link #isWhole()}
 * is true, so a draw keeps the single combined pass it always had.
 */
public final class GlintElementViews
{
    /** The glints that reach a group of shells, and the filter that limits a redraw of the shells to that group. */
    private record ShellGroup(RenderLayerSet membership, GlintTable table, Predicate<OutlineGeometryStyle> layers)
    {}

    /** A draw of the shells of a group. */
    @FunctionalInterface
    public interface ShellDraw
    {
        /**
         * @param view       the glints that reach the group
         * @param layers     the filter for the layers of the group, or {@code null} for all the shells
         * @param membership the render layers of the group, or {@code null} when every shell is drawn at once
         */
        void draw(GlintTable view, Predicate<OutlineGeometryStyle> layers, RenderLayerSet membership);
    }

    private final GlintTable table;
    private final GlintTable base;
    private final List<ShellGroup> groups;
    private final boolean shellsWhole;

    private GlintElementViews(GlintTable table, GlintTable base, List<ShellGroup> groups, boolean shellsWhole)
    {
        this.table = table;
        this.base = base;
        this.groups = groups;
        this.shellsWhole = shellsWhole;
    }

    /** @return the glints that reach the base form (including what its limbs carry), or {@code null} when there are none at all */
    public static GlintTable baseOf(GlintTable table)
    {
        return table == null ? null : table.forElement(RenderLayerSet.BASE);
    }

    /**
     * @param table  the glints of the form, or {@code null}
     * @param shells the shells of the outline (Geometry) that are drawn with these glints, or {@code null} when none is
     */
    public static GlintElementViews of(GlintTable table, OutlineGeometryTable shells)
    {
        GlintTable base = baseOf(table);
        List<ShellGroup> groups = new ArrayList<>();
        boolean whole = true;

        if (table != null && shells != null)
        {
            for (RenderLayerSet membership : shells.memberships())
            {
                GlintTable view = table.forElement(membership);

                whole &= view == table;

                if (!view.isEmpty())
                {
                    groups.add(new ShellGroup(membership, view, shells.stylesOf(membership)));
                }
            }
        }

        return new GlintElementViews(table, base, groups, whole);
    }

    /** @return the glints that reach the base form */
    public GlintTable base()
    {
        return this.base;
    }

    /** @return whether every glint reaches the base form and every shell: the draws that do both together keep their single pass */
    public boolean isWhole()
    {
        return this.base == this.table && this.shellsWhole;
    }

    /**
     * Runs a draw of the shells once for each group of shells that the same glints reach, with that view of the glints and the filter for
     * the layers of the group. When every glint reaches every shell it runs once with the whole table and no filter, as before.
     */
    public void eachShellGroup(BiConsumer<GlintTable, Predicate<OutlineGeometryStyle>> draw)
    {
        this.eachShellGroup((view, layers, membership) -> draw.accept(view, layers));
    }

    /** The same, telling each draw the render layers of the group it draws (so it can fade it by the alphas that reach it). */
    public void eachShellGroup(ShellDraw draw)
    {
        if (this.table == null)
        {
            return;
        }

        if (this.shellsWhole)
        {
            draw.draw(this.table, null, null);

            return;
        }

        for (ShellGroup group : this.groups)
        {
            draw.draw(group.table(), group.layers(), group.membership());
        }
    }

    /** @return the filter that accepts what both accept ({@code null} is "everything") */
    public static Predicate<OutlineGeometryStyle> both(Predicate<OutlineGeometryStyle> first, Predicate<OutlineGeometryStyle> second)
    {
        if (first == null)
        {
            return second;
        }

        return second == null ? first : first.and(second);
    }
}
