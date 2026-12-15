package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerRole;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;
import mchorse.bbs_mod.modifiers.renderlayers.ValueRenderLayerSet;
import mchorse.bbs_mod.modifiers.renderlayers.ValueRenderLayers;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.function.Supplier;

/**
 * The "Render layers" section of the inspector of a modifier: the layers it acts on (an effect), the layer of the contour it draws
 * (a Geometry outline) or both (a Visual outline: the layers it contours and the layer of its contour) (see the Render layers blueprints). It is the first thing under the title, since it is common to every modifier that
 * draws. Each list is a column of integer fields with a remove icon, and an add icon that offers the layers already used in the
 * stack and the next free one. The numbers are plain integers: the fields have no expression, so they take no variable. They are
 * not animatable; a change is written straight to the modifier, as the other values that are not keyed.
 */
public class UIModifierRenderLayersSection extends UIElement
{
    /** The most trackpads in a row, and the width one needs (the trackpad and its remove icon): the columns follow the width of the section. */
    private static final int MAX_PER_ROW = 6;
    private static final int CELL_WIDTH = 64;

    /** The included layers, always under the same title whatever the type: what an effect acts on, what an outline contours, the layers the shells of a Geometry outline belong to. */
    private final LayerList included = new LayerList(UIKeys.FORMS_EDITORS_MODIFIERS_RENDER_LAYERS_INCLUDED);
    /** The layer of the contour of a Visual outline (its output layers): another thing, with its own title. */
    private final LayerList contour = new LayerList(UIKeys.FORMS_EDITORS_MODIFIERS_RENDER_LAYERS_OUTPUT);
    private final UIText notice = new UIText().color(Colors.ORANGE, true);
    private final UIText contourNotice = new UIText().color(Colors.ORANGE, true);

    /** Lays the inspector out again after the content of the section changed (the frame that holds it: the column and the scroll around it need a full pass). */
    private Runnable relayout;

    private Modifier modifier;
    /** The list of an element of its own, instead of the lists of the modifier; {@code null} for those. */
    private ValueRenderLayerSet element;
    private RenderLayerRole role = RenderLayerRole.NONE;
    private Supplier<List<Modifier>> hostModifiers = List::of;

    public UIModifierRenderLayersSection(Runnable relayout)
    {
        super();

        this.relayout = relayout;
        this.column(2).vertical().stretch().padding(2);
    }

    /** Changes who lays the inspector out again: the frame of the header that unfolds this section. */
    public void setRelayout(Runnable relayout)
    {
        this.relayout = relayout == null ? () -> {} : relayout;
    }

    /**
     * @param modifier the modifier shown, or {@code null}
     * @param role     what the type does with the render layers; with {@link RenderLayerRole#NONE} the panel does not mount the section
     * @param host     the modifiers of the same stack, to suggest the layers already in use
     */
    public void bind(Modifier modifier, RenderLayerRole role, Supplier<List<Modifier>> host)
    {
        this.modifier = modifier;
        this.element = null;
        this.role = modifier == null || role == null ? RenderLayerRole.NONE : role;
        this.hostModifiers = host == null ? List::of : host;

        this.refresh();
    }

    /**
     * Shows one list that is not of the modifier as a whole: the layers an element it draws is in, when it has its own.
     *
     * @param host the modifiers of the same stack, to suggest the layers already in use
     */
    public void bindElement(Modifier modifier, ValueRenderLayerSet element, Supplier<List<Modifier>> host)
    {
        this.modifier = modifier;
        this.element = element;
        this.role = RenderLayerRole.SOURCE;
        this.hostModifiers = host == null ? List::of : host;

        this.refresh();
    }

    /** Reads the modifier again (the lists, the empty notices) after a change that did not come from here. */
    public void refresh()
    {
        if (this.modifier == null || !this.role.hasSection())
        {
            return;
        }

        ValueRenderLayers layers = this.modifier.renderLayers;
        boolean effect = this.role == RenderLayerRole.EFFECT;
        boolean source = this.role == RenderLayerRole.SOURCE;
        boolean both = this.role == RenderLayerRole.BOTH;
        List<UIElement> shown = new ArrayList<>();

        ValueRenderLayerSet main = this.element == null ? layers.included : this.element;

        /* The same list, the same title, for every type; the tip says what it means for each */
        this.included.bind(main, UIKeys.FORMS_EDITORS_MODIFIERS_RENDER_LAYERS_TIP.get(effect ? "included" : source ? "included_source" : "outlines"));
        shown.add(this.included);

        if (main.get().isEmpty())
        {
            this.notice.text(UIKeys.FORMS_EDITORS_MODIFIERS_RENDER_LAYERS_TIP.get(effect ? "empty" : source ? "empty_source" : "empty_outlines"));
            shown.add(this.notice);
        }

        /* Only a Visual outline has a second list: the layers its contour belongs to */
        if (both)
        {
            this.contour.bind(layers.output, UIKeys.FORMS_EDITORS_MODIFIERS_RENDER_LAYERS_TIP.get("output"));
            shown.add(this.contour);

            if (layers.output.get().isEmpty())
            {
                this.contourNotice.text(UIKeys.FORMS_EDITORS_MODIFIERS_RENDER_LAYERS_TIP.get("empty_output"));
                shown.add(this.contourNotice);
            }
        }

        /* Only what is shown is mounted: a hidden element in the column still takes its place, and leaves a gap */
        this.removeAll();
        this.add(shown.toArray(new UIElement[0]));
        this.relayout.run();
    }

    /** @return the layers in use by the modifiers of the stack (the included and the output ones) and the base form, ascending */
    private List<Integer> layersInUse()
    {
        TreeSet<Integer> used = new TreeSet<>();

        used.add(0);

        for (Modifier other : this.hostModifiers.get())
        {
            used.addAll(other.renderLayers.included.get().toList());
            used.addAll(other.renderLayers.output.get().toList());
        }

        if (this.element != null)
        {
            used.addAll(this.modifier.renderLayers.included.get().toList());
        }

        return new ArrayList<>(used);
    }

    /**
     * One list of layer numbers: a header with the add icon, and the numbers as trackpads, each with its remove icon, in rows of up to {@link #MAX_PER_ROW} that the width of the section decides
     * (see {@link #layout}). The slots are the ones the author sees: the same number can be in two of them (the set that is stored has it once), and a slot that repeats a number of another
     * does nothing; they are not merged when a number is changed to one that is already there.
     */
    private final class LayerList extends UIElement
    {
        private final UIElement rows = new UIElement();
        private final UIIcon addIcon;
        private ValueRenderLayerSet value;
        private IKey tip = IKey.EMPTY;
        /** The numbers of the trackpads, in order, repeats included. */
        private final List<Integer> slots = new ArrayList<>();
        /** How many trackpads the rows hold now (from the width), and whether the rows must be built again whatever the value says. */
        private int perRow = 3;
        private boolean dirty = true;

        private LayerList(IKey title)
        {
            super();

            this.addIcon = new UIIcon(Icons.ADD, (b) -> this.openMenu());
            this.addIcon.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_RENDER_LAYERS_TIP.get("add"));
            this.rows.column(2).vertical().stretch();
            this.column(2).vertical().stretch();
            this.add(UI.labelRow(title, 20, this.addIcon), this.rows);
        }

        private void bind(ValueRenderLayerSet value, IKey tip)
        {
            /* The slots are kept while they still make the set the value holds (a drag on one must not lose it, and the repeats stay) */
            boolean same = value == this.value && RenderLayerSet.of(this.slots).equals(value.get());

            this.value = value;
            this.tip = tip;

            if (same && !this.dirty)
            {
                return;
            }

            if (!same)
            {
                this.slots.clear();
                this.slots.addAll(value.get().toList());
            }

            this.dirty = false;
            this.layout();
        }

        /** Builds the rows from the slots: {@link #perRow} trackpads each, the last row completed with spaces so every trackpad has the same width. */
        private void layout()
        {
            this.rows.removeAll();

            for (int start = 0; start < this.slots.size(); start += this.perRow)
            {
                UIElement row = new UIElement();

                row.row(2).preferred(0).height(20);

                for (int i = start; i < start + this.perRow; i++)
                {
                    row.add(i < this.slots.size() ? this.cell(i) : new UIElement());
                }

                this.rows.add(row);
            }

            this.rows.resize();
            this.resize();
        }

        /** The columns the width allows (at least one, at most {@link #MAX_PER_ROW}); the rows are built again when it changes. */
        @Override
        public void resize()
        {
            super.resize();

            int per = Math.max(1, Math.min(MAX_PER_ROW, this.area.w / CELL_WIDTH));

            if (this.area.w > 0 && per != this.perRow)
            {
                this.perRow = per;
                this.layout();
            }
        }

        private UIElement cell(int index)
        {
            UITrackpad[] self = {null};
            UITrackpad field = new UITrackpad((v) ->
            {
                /* The upper limit is kept here, not by the trackpad: a trackpad with both limits is drawn and dragged as a slider that takes the whole width of its cell */
                int to = Math.max(RenderLayerSet.MIN, Math.min(RenderLayerSet.MAX, v.intValue()));

                if (to != v.intValue() && self[0] != null)
                {
                    self[0].setValue(to);
                }

                this.change(index, to);
            });

            self[0] = field;

            /* No expression(...): the field takes a plain integer, never a variable of the timeline. Only the lower limit: a bounded range makes the trackpad a slider */
            field.limit(RenderLayerSet.MIN).integer();
            field.setValue(this.slots.get(index));
            field.tooltip(this.tip);

            UIIcon remove = new UIIcon(Icons.REMOVE, (b) -> this.remove(index));

            remove.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_RENDER_LAYERS_TIP.get("remove"));

            return UI.labelRow(field, 20, remove);
        }

        /** Changes the number of a slot. A number that another slot already has is kept: the two slots stay (the second does nothing). */
        private void change(int index, int to)
        {
            if (index >= this.slots.size() || this.slots.get(index) == to)
            {
                return;
            }

            this.slots.set(index, to);
            this.write(false);
        }

        private void remove(int index)
        {
            if (index < this.slots.size())
            {
                this.slots.remove(index);
                this.write(true);
            }
        }

        private void add(int layer)
        {
            this.slots.add(layer);
            this.write(true);
        }

        /** Stores the set the slots make; the rows are built again only when asked (a drag must keep the field it is dragging). */
        private void write(boolean rebuild)
        {
            if (this.value == null)
            {
                return;
            }

            RenderLayerSet next = RenderLayerSet.of(this.slots);

            if (!next.equals(this.value.get()))
            {
                this.value.set(next);
            }

            if (rebuild)
            {
                this.dirty = true;
                UIModifierRenderLayersSection.this.refresh();
            }
        }

        private void openMenu()
        {
            UIContext context = this.getContext();

            if (context == null || this.value == null)
            {
                return;
            }

            RenderLayerSet current = this.value.get();
            List<Integer> offers = new ArrayList<>();

            for (int layer : UIModifierRenderLayersSection.this.layersInUse())
            {
                if (!current.contains(layer))
                {
                    offers.add(layer);
                }
            }

            List<Integer> inUse = UIModifierRenderLayersSection.this.layersInUse();
            int next = 0;

            while (next <= RenderLayerSet.MAX && (current.contains(next) || inUse.contains(next)))
            {
                next++;
            }

            int free = next;

            context.replaceContextMenu((menu) ->
            {
                for (int layer : offers)
                {
                    menu.action(Icons.ADD, IKey.raw(String.valueOf(layer)), () -> this.add(layer));
                }

                if (free <= RenderLayerSet.MAX)
                {
                    menu.action(Icons.ADD, UIKeys.FORMS_EDITORS_MODIFIERS_RENDER_LAYERS_NEXT, () -> this.add(free));
                }
            });
        }
    }
}
