package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerRole;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;
import mchorse.bbs_mod.modifiers.renderlayers.ValueRenderLayerSet;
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
 * The "Render layers" section of the inspector of a modifier: the list of layers it is included in and, for an effect, the list
 * it excludes (see the Render layers blueprint). It is the first thing under the title, since it is common to every modifier that
 * draws. Each list is a column of integer fields with a remove icon, and an add icon that offers the layers already used in the
 * stack and the next free one. The numbers are plain integers: the fields have no expression, so they take no variable. They are
 * not animatable; a change is written straight to the modifier, as the other values that are not keyed.
 */
public class UIModifierRenderLayersSection extends UIElement
{
    private final LayerList included = new LayerList(UIKeys.FORMS_EDITORS_MODIFIERS_RENDER_LAYERS_INCLUDED);
    private final LayerList excluded = new LayerList(UIKeys.FORMS_EDITORS_MODIFIERS_RENDER_LAYERS_EXCLUDED);
    private final UIText notice = new UIText().color(Colors.ORANGE, true);

    private Modifier modifier;
    private RenderLayerRole role = RenderLayerRole.NONE;
    private Supplier<List<Modifier>> hostModifiers = List::of;

    public UIModifierRenderLayersSection()
    {
        super();

        this.column(0).vertical().stretch();
        this.add(UIModifierSections.section("render_layers", UIKeys.FORMS_EDITORS_MODIFIERS_RENDER_LAYERS, true, this.included, this.excluded, this.notice));
        this.setVisible(false);
    }

    /**
     * @param modifier the modifier shown, or {@code null}
     * @param role     what the type does with the render layers; {@link RenderLayerRole#NONE} hides the section
     * @param host     the modifiers of the same stack, to suggest the layers already in use
     */
    public void bind(Modifier modifier, RenderLayerRole role, Supplier<List<Modifier>> host)
    {
        this.modifier = modifier;
        this.role = modifier == null || role == null ? RenderLayerRole.NONE : role;
        this.hostModifiers = host == null ? List::of : host;

        this.setVisible(this.role.hasSection());
        this.refresh();
    }

    /** Reads the modifier again (the lists, the empty notice) after a change that did not come from here. */
    public void refresh()
    {
        if (this.modifier == null || !this.role.hasSection())
        {
            return;
        }

        this.included.bind(this.modifier.renderLayers.included, this.role == RenderLayerRole.SOURCE
            ? UIKeys.FORMS_EDITORS_MODIFIERS_RENDER_LAYERS_TIP.get("included_source")
            : UIKeys.FORMS_EDITORS_MODIFIERS_RENDER_LAYERS_TIP.get("included"));
        this.excluded.bind(this.modifier.renderLayers.excluded, UIKeys.FORMS_EDITORS_MODIFIERS_RENDER_LAYERS_TIP.get("excluded"));
        this.excluded.setVisible(this.role.showsExcluded());

        boolean empty = this.modifier.renderLayers.included.get().isEmpty();

        this.notice.setVisible(empty);

        if (empty)
        {
            this.notice.text(this.role == RenderLayerRole.SOURCE
                ? UIKeys.FORMS_EDITORS_MODIFIERS_RENDER_LAYERS_TIP.get("empty_source")
                : UIKeys.FORMS_EDITORS_MODIFIERS_RENDER_LAYERS_TIP.get("empty"));
        }

        this.relayoutUp();
    }

    private void relayoutUp()
    {
        UIElement parent = this.getParent();

        if (parent != null)
        {
            parent.resize();
        }
    }

    /** @return the layers in use by the modifiers of the stack (both lists) and the base form, ascending */
    private List<Integer> layersInUse()
    {
        TreeSet<Integer> used = new TreeSet<>();

        used.add(0);

        for (Modifier other : this.hostModifiers.get())
        {
            used.addAll(other.renderLayers.included.get().toList());
            used.addAll(other.renderLayers.excluded.get().toList());
        }

        return new ArrayList<>(used);
    }

    /** One list of layer numbers: a header with the add icon, and a row per number. */
    private final class LayerList extends UIElement
    {
        private final UIElement rows = new UIElement();
        private final UIIcon addIcon;
        private ValueRenderLayerSet value;
        /** The numbers the rows show now: the rows are kept while they still match the value (a drag on one must not lose it). */
        private List<Integer> shown = List.of();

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
            List<Integer> layers = value.get().toList();

            if (value == this.value && layers.equals(this.shown))
            {
                return;
            }

            this.value = value;
            this.shown = layers;
            this.rows.removeAll();

            for (int layer : value.get().toList())
            {
                this.rows.add(this.row(layer, tip));
            }

            this.rows.resize();
            this.resize();
        }

        private UIElement row(int layer, IKey tip)
        {
            /* The number the row holds now: a drag writes at every step, so the row must know what it wrote last */
            int[] held = {layer};
            UITrackpad field = new UITrackpad((v) ->
            {
                this.change(held[0], v.intValue());
                held[0] = v.intValue();
            });

            /* No expression(...): the field takes a plain integer, never a variable of the timeline */
            field.limit(RenderLayerSet.MIN, RenderLayerSet.MAX, true);
            field.setValue(layer);
            field.tooltip(tip);

            UIIcon remove = new UIIcon(Icons.REMOVE, (b) -> this.write(this.value.get().without(held[0]), true));

            remove.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_RENDER_LAYERS_TIP.get("remove"));

            return UI.labelRow(field, 20, remove);
        }

        /** Moves a number: the layer that was {@code from} becomes {@code to} (when it is already in the list the two merge). */
        private void change(int from, int to)
        {
            if (from == to)
            {
                return;
            }

            RenderLayerSet next = this.value.get().without(from).with(to);

            /* The rows are rebuilt only when two numbers merged: a drag must keep the field it is dragging */
            this.write(next, next.size() < this.value.get().size());
        }

        private void write(RenderLayerSet next, boolean rebuild)
        {
            if (this.value == null || next.equals(this.value.get()))
            {
                return;
            }

            this.value.set(next);
            /* A rebuild must not be skipped as "already shown" */
            this.shown = rebuild ? null : next.toList();

            if (rebuild)
            {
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
                    menu.action(Icons.ADD, IKey.raw(String.valueOf(layer)), () -> this.write(this.value.get().with(layer), true));
                }

                if (free <= RenderLayerSet.MAX)
                {
                    menu.action(Icons.ADD, UIKeys.FORMS_EDITORS_MODIFIERS_RENDER_LAYERS_NEXT, () -> this.write(this.value.get().with(free), true));
                }
            });
        }
    }
}
