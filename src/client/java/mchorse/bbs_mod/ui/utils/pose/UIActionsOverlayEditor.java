package mchorse.bbs_mod.ui.utils.pose;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.ActionConfig;
import mchorse.bbs_mod.cubic.animation.ActionConfigPatch;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.animation.ActionsOverlay;
import mchorse.bbs_mod.cubic.animation.IAnimator;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.utils.UI;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Editor of one key of an Action Overlay. The list holds the action slots; a slot that is not overridden is {@code <none>} and the
 * layer below decides it. An overridden slot shows one row per field of its config with a check: only the checked fields are
 * overridden, the rest stay {@code <none>}. An unchecked field shows, for reference, the value of the layer below.
 */
public class UIActionsOverlayEditor extends UIElement
{
    private final UIStringList slots;
    private final UIToggle override;
    private final UISearchList<String> animations;
    private final List<Row> rows = new ArrayList<>();
    private final UIElement fields;
    private final Runnable preCallback;
    private final Runnable postCallback;

    private ActionsOverlay overlay = new ActionsOverlay();
    private ActionsConfig below = new ActionsConfig();
    private String selected = "idle";
    private boolean refreshing;

    /**
     * One field of a slot: its check (none for a switch, whose one selector has the three states), its control, the element that goes in
     * the editor, and how they read and write the patch.
     */
    private static final class Row
    {
        private final UIToggle mark;
        private final UIElement control;
        private final UIElement view;
        private final Function<ActionConfigPatch, Boolean> marked;
        private final BiConsumer<ActionConfigPatch, Boolean> unmark;
        private final Runnable writeFromControl;
        private final BiConsumer<ActionConfigPatch, ActionConfig> show;

        private Row(UIToggle mark, UIElement control, UIElement view, Function<ActionConfigPatch, Boolean> marked, BiConsumer<ActionConfigPatch, Boolean> unmark,
            Runnable writeFromControl, BiConsumer<ActionConfigPatch, ActionConfig> show)
        {
            this.mark = mark;
            this.control = control;
            this.view = view;
            this.marked = marked;
            this.unmark = unmark;
            this.writeFromControl = writeFromControl;
            this.show = show;
        }
    }

    public UIActionsOverlayEditor(Runnable preCallback, Runnable postCallback)
    {
        this.preCallback = preCallback;
        this.postCallback = postCallback;

        this.slots = new UIStringList((list) -> this.pickSlot(list.get(0)));
        this.slots.scroll.cancelScrolling();
        this.slots.background().h(112);

        this.override = new UIToggle(UIKeys.FORMS_EDITORS_MODIFIERS_ACTIONS_OVERRIDE, (toggle) -> this.toggleSlot(toggle.getValue()));
        this.override.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_ACTIONS_OVERRIDE_TOOLTIP);

        this.animations = new UISearchList<>(new UIStringList((list) -> this.edit(() -> this.writeName())));
        this.animations.list.cancelScrollEdge();
        this.animations.label(UIKeys.GENERAL_SEARCH).list.background();
        this.animations.h(112);

        this.fields = UI.column(5, 0);
        this.buildRows();

        UISearchList<String> slotSearch = new UISearchList<>(this.slots);

        slotSearch.label(UIKeys.GENERAL_SEARCH).h(132);

        this.column().vertical().stretch();
        this.add(
            new UISection(UIKeys.FORMS_EDITORS_MODEL_ACTIONS, slotSearch),
            new UISection(UIKeys.FORMS_EDITORS_ACTIONS_ANIMATIONS, UI.column(5, 0, this.override, this.fields)).marginTop(4)
        );
    }

    private void buildRows()
    {
        this.rows.add(this.nameRow());
        this.rows.add(this.boolRow(UIKeys.FORMS_EDITORS_ACTIONS_LOOPS, (p) -> p.loop, (p, v) -> p.loop = v));
        this.rows.add(this.numberRow(UIKeys.FORMS_EDITORS_ACTIONS_SPEED, false, -1000000D, (p) -> p.speed == null ? null : (double) p.speed,
            (p, v) -> p.speed = v == null ? null : v.floatValue(), (c) -> (double) c.speed));
        this.rows.add(this.numberRow(UIKeys.FORMS_EDITORS_ACTIONS_FADE, false, 0D, (p) -> p.fade == null ? null : (double) p.fade,
            (p, v) -> p.fade = v == null ? null : v.floatValue(), (c) -> (double) c.fade));
        this.rows.add(this.numberRow(UIKeys.FORMS_EDITORS_ACTIONS_TICK, true, 0D, (p) -> p.tick == null ? null : (double) p.tick,
            (p, v) -> p.tick = v == null ? null : v.intValue(), (c) -> (double) c.tick));
        this.rows.add(this.numberRow(UIKeys.ACTIONS_FADE_OUT, false, -1D, (p) -> p.fadeOut == null ? null : (double) p.fadeOut,
            (p, v) -> p.fadeOut = v == null ? null : v.floatValue(), (c) -> (double) c.fadeOut));
        this.rows.add(this.boolRow(UIKeys.ACTIONS_SMOOTH, (p) -> p.smooth, (p, v) -> p.smooth = v));
        this.rows.add(this.boolRow(UIKeys.ACTIONS_INTERRUPTIBLE, (p) -> p.interruptible, (p, v) -> p.interruptible = v));
        this.rows.add(this.numberRow(UIKeys.ACTIONS_PRIORITY, true, -1D, (p) -> p.priority == null ? null : (double) p.priority,
            (p, v) -> p.priority = v == null ? null : v.intValue(), (c) -> (double) c.priority));
        this.rows.add(this.textRow(UIKeys.ACTIONS_SYNC_GROUP, (p) -> p.syncGroup, (p, v) -> p.syncGroup = v, (c) -> c.syncGroup));
        this.rows.add(this.textRow(UIKeys.ACTIONS_BONES, (p) -> p.bones, (p, v) -> p.bones = v, (c) -> c.bones));

        for (Row row : this.rows)
        {
            if (row.mark == null)
            {
                this.fields.add(row.view);
            }
            else
            {
                this.fields.add(row.mark, row.control);
            }
        }
    }

    private UIToggle markToggle(IKey label, Runnable onChange)
    {
        UIToggle mark = new UIToggle(label, (toggle) -> onChange.run());

        mark.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_ACTIONS_FIELD_TOOLTIP);

        return mark;
    }

    /**
     * The animation of the slot: the list, with {@code <none>} first. {@code <none>} is not marked, so the animation of the layer below
     * (the actions track and the model) is kept and followed; choosing an animation marks it and overrides the one below. It has no check
     * of its own, as the switches have none.
     */
    private Row nameRow()
    {
        UIElement view = UI.column(5, 0, UI.label(UIKeys.FORMS_EDITORS_ACTIONS_ANIMATIONS).tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_ACTIONS_ANIMATION_TOOLTIP), this.animations);

        return new Row(null, this.animations, view, (p) -> p.name != null, (p, v) -> p.name = null, () ->
        {}, (p, c) ->
        {
            this.animations.list.setCurrentScroll(p != null && p.name != null ? p.name : "");

            if (this.animations.list.getIndex() == -1)
            {
                this.animations.list.setIndex(0);
            }
        });
    }

    private void writeName()
    {
        ActionConfigPatch patch = this.patch();

        if (patch != null)
        {
            patch.name = this.animations.list.getIndex() <= 0 ? null : this.animations.list.getCurrentFirst();
        }
    }

    /**
     * A switch of the slot: one selector with the three states, {@code <none>} (not marked: the layer below decides and is followed when
     * it changes), Off and On (marked: the value is set, overriding the one below even if it is equal).
     */
    private Row boolRow(IKey label, Function<ActionConfigPatch, Boolean> get, BiConsumer<ActionConfigPatch, Boolean> set)
    {
        UICirculate control = new UICirculate((circulate) -> this.edit(() ->
        {
            ActionConfigPatch patch = this.patch();

            if (patch != null)
            {
                int state = circulate.getValue();

                set.accept(patch, state == 0 ? null : state == 2);
            }
        }));

        control.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_ACTIONS_STATE_DEFAULT);
        control.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_ACTIONS_STATE_OFF);
        control.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_ACTIONS_STATE_ON);
        control.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_ACTIONS_BOOL_TOOLTIP);

        UIElement view = UI.labelRow(label, control);

        return new Row(null, control, view, (p) -> get.apply(p) != null, (p, v) -> set.accept(p, null), () ->
        {}, (p, c) ->
        {
            Boolean value = p == null ? null : get.apply(p);

            control.setValue(value == null ? 0 : value ? 2 : 1);
        });
    }

    private Row numberRow(IKey label, boolean integer, double min, Function<ActionConfigPatch, Double> get, BiConsumer<ActionConfigPatch, Double> set,
        Function<ActionConfig, Double> def)
    {
        Row[] self = new Row[1];
        UIToggle mark = this.markToggle(label, () -> this.toggleField(self[0]));
        UITrackpad control = new UITrackpad((value) -> this.edit(() ->
        {
            ActionConfigPatch patch = this.patch();

            if (patch != null && get.apply(patch) != null)
            {
                set.accept(patch, value);
            }
        }));

        control.limit(min);

        if (integer)
        {
            control.integer();
        }

        self[0] = new Row(mark, control, control, (p) -> get.apply(p) != null, (p, v) -> set.accept(p, null), () -> set.accept(this.patch(), control.getValue()), (p, c) ->
        {
            Double value = p == null ? null : get.apply(p);

            control.setValue(value != null ? value : def.apply(c));
        });

        return self[0];
    }

    private Row textRow(IKey label, Function<ActionConfigPatch, String> get, BiConsumer<ActionConfigPatch, String> set, Function<ActionConfig, String> def)
    {
        Row[] self = new Row[1];
        UIToggle mark = this.markToggle(label, () -> this.toggleField(self[0]));
        UITextbox control = new UITextbox((text) -> this.edit(() ->
        {
            ActionConfigPatch patch = this.patch();

            if (patch != null && get.apply(patch) != null)
            {
                set.accept(patch, text);
            }
        }));

        self[0] = new Row(mark, control, control, (p) -> get.apply(p) != null, (p, v) -> set.accept(p, null), () -> set.accept(this.patch(), control.getText()), (p, c) ->
        {
            String value = p == null ? null : get.apply(p);

            control.setText(value != null ? value : def.apply(c));
        });

        return self[0];
    }

    /** The patch of the selected slot, or {@code null} while the slot is {@code <none>}. */
    private ActionConfigPatch patch()
    {
        return this.overlay.slots.get(this.selected);
    }

    private void edit(Runnable change)
    {
        if (this.refreshing)
        {
            return;
        }

        this.run(this.preCallback);
        change.run();
        this.run(this.postCallback);
    }

    private void run(Runnable callback)
    {
        if (callback != null)
        {
            callback.run();
        }
    }

    private void toggleSlot(boolean on)
    {
        if (this.refreshing)
        {
            return;
        }

        this.run(this.preCallback);

        ActionConfigPatch stored = this.patch();

        if (stored == null && on)
        {
            this.overlay.slots.put(this.selected, new ActionConfigPatch());
        }
        else if (stored != null)
        {
            /* Off keeps the marks and the values (they come back when it is switched on) and applies none of them */
            stored.active = on;
        }

        this.run(this.postCallback);
        this.refresh();
    }

    private void toggleField(Row row)
    {
        if (this.refreshing || this.patch() == null)
        {
            return;
        }

        this.run(this.preCallback);

        if (row.mark.getValue())
        {
            /* A new mark starts from what the control shows: the value of the layer below */
            row.writeFromControl.run();
        }
        else
        {
            row.unmark.accept(this.patch(), null);
        }

        this.run(this.postCallback);
        this.refresh();
    }

    private void pickSlot(String slot)
    {
        this.selected = slot;
        this.refresh();
    }

    /** Shows the selected slot: its switch, the check and the value of every field. */
    private void refresh()
    {
        this.refreshing = true;

        ActionConfigPatch patch = this.patch();
        ActionConfig below = this.below.getConfig(this.selected);
        boolean overridden = patch != null && patch.active;

        this.override.setValue(overridden);

        for (Row row : this.rows)
        {
            boolean marked = patch != null && row.marked.apply(patch);

            if (row.mark == null)
            {
                /* A switch: its one selector is the three states, and it works while the slot is overridden */
                row.control.setEnabled(overridden);
            }
            else
            {
                row.mark.setValue(marked);
                row.mark.setEnabled(overridden);
                row.control.setEnabled(overridden && marked);
            }

            row.show.accept(patch, below);
        }

        this.refreshing = false;
    }

    /** @param form the model form the track is about, or {@code null} when it is not known (the slot list is then the overlay's own) */
    public void setOverlay(ActionsOverlay overlay, ModelForm form)
    {
        this.overlay = overlay;

        Collection<String> animations = null;
        Collection<String> actions = null;

        this.below = new ActionsConfig();

        if (form != null && FormUtilsClient.getRenderer(form) instanceof ModelFormRenderer renderer)
        {
            ModelInstance model = renderer.getModel();

            renderer.ensureAnimator(0F);

            IAnimator animator = renderer.getAnimator();

            animations = model != null ? model.animations.animations.keySet() : null;
            actions = animator != null ? animator.getActions() : null;
            this.below = model == null ? form.actions.get() : ActionsConfig.resolve(model.actions, form.actions.get());
        }

        this.animations.list.clear();

        if (animations != null)
        {
            this.animations.list.add(animations);
            this.animations.list.sort();
            this.animations.list.getList().add(0, UIKeys.FORMS_EDITORS_MODIFIERS_ACTIONS_STATE_DEFAULT.get());
            this.animations.list.update();
        }

        /* A slot the overlay overrides stays listed even when the model no longer has it, so no data is hidden */
        Set<String> names = new LinkedHashSet<>(actions == null ? List.of() : actions);

        names.addAll(overlay.slots.keySet());
        this.slots.clear();
        this.slots.add(names);
        this.slots.sort();

        this.selected = names.contains(this.selected) ? this.selected : names.isEmpty() ? "idle" : this.slots.getList().get(0);
        this.slots.setCurrentScroll(this.selected);
        this.refresh();
    }

    @Override
    public void collectUndoData(MapType data)
    {
        super.collectUndoData(data);

        data.putString("action", this.selected);
    }

    @Override
    public void applyUndoData(MapType data)
    {
        super.applyUndoData(data);

        this.pickSlot(data.getString("action"));
        this.slots.setCurrentScroll(this.selected);
    }
}
