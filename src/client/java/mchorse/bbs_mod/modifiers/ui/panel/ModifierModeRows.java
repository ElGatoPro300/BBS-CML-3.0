package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.utils.ITextColoring;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.tooltips.ITooltip;
import mchorse.bbs_mod.ui.framework.tooltips.LabelTooltip;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The rows of a modifier inspector that only matter in some modes, the way the particle editor leaves out the fields a
 * mode does not use. A row is <b>left out</b> when the mode is stored (it only changes on a click), and <b>dimmed</b> when
 * the mode is keyed: its label goes grey and says it is not used, but the row keeps its place and can still be edited
 * (the value is used at the keys where the mode is on), so the panel does not change height while the playhead moves.
 * <p>
 * One instance per panel: it remembers the colour and the tooltip a dimmed label had, to give them back.
 */
public final class ModifierModeRows
{
    private static final int DIMMED = Colors.GRAY;

    private final Map<UIElement, Saved> saved = new HashMap<>();

    /**
     * Puts the rows of a section back in their order, leaving out the ones {@code shown} refuses. Rows that are not
     * listed are dropped, so {@code order} is every row of the section.
     *
     * @return whether the rows of the section changed (the inspector then needs a new layout)
     */
    public boolean layout(UISection section, UIElement[] order, Predicate<UIElement> shown)
    {
        List<UIElement> wanted = new ArrayList<>();

        for (UIElement row : order)
        {
            if (shown.test(row))
            {
                wanted.add(row);
            }
        }

        if (wanted.equals(section.fields.getChildren()))
        {
            return false;
        }

        section.fields.removeAll();

        for (UIElement row : wanted)
        {
            section.fields.add(row);
        }

        section.syncHeight();

        return true;
    }

    /** Dims or restores the label of each row (a {@code labelRow}, a toggle or a whole section). */
    public void dim(boolean dimmed, UIElement... rows)
    {
        for (UIElement row : rows)
        {
            this.dim(row, dimmed);
        }
    }

    private void dim(UIElement row, boolean dimmed)
    {
        UIElement label = labelOf(row);

        if (label == null)
        {
            return;
        }

        if (dimmed)
        {
            if (!this.saved.containsKey(label))
            {
                this.saved.put(label, new Saved(colorOf(label), label.tooltip));
            }

            ((ITextColoring) label).setColor(DIMMED, true);
            label.tooltip = new LabelTooltip(UIKeys.FORMS_EDITORS_MODIFIERS_NOT_USED_BY_MODE, Direction.BOTTOM);
        }
        else
        {
            Saved before = this.saved.remove(label);

            if (before != null)
            {
                ((ITextColoring) label).setColor(before.color, true);
                label.tooltip = before.tooltip;
            }
        }
    }

    /** The element that carries the text of a row: the title of a section, a toggle, or the label of a {@code labelRow}. */
    private static UIElement labelOf(UIElement row)
    {
        if (row instanceof UISection section)
        {
            return section.title;
        }

        if (row instanceof ITextColoring)
        {
            return row;
        }

        for (IUIElement child : row.getChildren())
        {
            if (child instanceof UILabel label)
            {
                return label;
            }
        }

        return null;
    }

    private static int colorOf(UIElement label)
    {
        if (label instanceof UILabel text)
        {
            return text.color;
        }

        if (label instanceof UIToggle toggle)
        {
            return toggle.color;
        }

        return Colors.WHITE;
    }

    private record Saved(int color, ITooltip tooltip)
    {}
}
