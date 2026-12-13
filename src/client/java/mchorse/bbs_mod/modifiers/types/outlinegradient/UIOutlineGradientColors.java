package mchorse.bbs_mod.modifiers.types.outlinegradient;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierColor;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradientStops;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierAnimatableSink;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UIGradientBar;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.Direction;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The colors of a custom gradient in the inspector of an outline (Geometry or Visual): a bar that shows the gradient with its colors as handles
 * (drag one to move it; right click adds a color at the mouse or removes the picked one), and the color and the position of the picked color. The
 * colors and the positions are keyed through the sink of the timeline like the rest of the panel, and a track driven by a variable shows the value
 * it has at the playhead; the number of colors is stored. Removing a color takes its keys with it, as one undo step: the tracks of the colors are by
 * place in the list, so the keys of the tracks are given to the places they move to. The order of the colors in the list does not matter, since they
 * are used by position. What is around the colors (the scale, the transform) is the panel's.
 */
public final class UIOutlineGradientColors
{
    /** What the editor needs of the panel it is in. */
    public interface Host
    {
        /** A trackpad of a keyed parameter: it writes through the sink, or {@code stored} in the form editor. */
        UITrackpad trackpad(String param, Consumer<Float> stored);

        /** The value of a parameter at the playhead, or {@code stored} in the form editor. */
        float read(String param, float stored);

        /** The sink of the timeline that keys the values; {@code null} in the form editor, where they are stored. */
        ModifierAnimatableSink sink();

        /** Lays the inspector out again after a part of it was rebuilt, keeping the scroll. */
        void relayout();

        /** Writes the four channels of a packed color through the sink, to the params that begin with {@code prefix}. */
        void writeChannels(String prefix, int argb);
    }

    /**
     * The color that was picked on each modifier, kept while the game runs: a write to a track rebuilds the panel (and with it this
     * editor), which would otherwise pick the first color again.
     */
    private static final Map<String, Integer> PICKED = new HashMap<>();

    private final Host panel;
    private final UIColor[] colors = new UIColor[OutlineGradient.MAX_STOPS];
    private final UITrackpad[] positions = new UITrackpad[OutlineGradient.MAX_STOPS];
    private final UIElement[] colorRows = new UIElement[OutlineGradient.MAX_STOPS];
    private final Bar bar = new Bar();
    private final UIElement rowBox = UI.column(2);
    private final UIElement colorBox = UI.column(2);

    private Modifier outline;
    private OutlineGradientStops stops;
    private boolean suppress;
    private boolean dragging;
    private int shown = -1;

    /** The bar of the gradient: its colors and positions are the ones the tracks have at the playhead. */
    private final class Bar extends UIGradientBar
    {
        @Override
        protected int stopCount()
        {
            return UIOutlineGradientColors.this.stops == null ? 0 : UIOutlineGradientColors.this.stops.shown();
        }

        @Override
        protected int stopColor(int index)
        {
            return UIOutlineGradientColors.this.color(index);
        }

        @Override
        protected float stopPosition(int index)
        {
            return UIOutlineGradientColors.this.position(index);
        }

        @Override
        protected float range()
        {
            return 1F;
        }

        @Override
        protected int moveStop(int index, float position)
        {
            UIOutlineGradientColors.this.writePosition(index, position);
            UIOutlineGradientColors.this.positions[index].setValue(position);

            return index;
        }

        @Override
        protected void addStop(float position)
        {
            UIOutlineGradientColors.this.addColorAt(position, this.colorAt(position));
        }

        @Override
        protected void removeStop(int index)
        {
            UIOutlineGradientColors.this.remove(index);
        }

        @Override
        protected boolean canRemove()
        {
            return UIOutlineGradientColors.this.stops != null && UIOutlineGradientColors.this.stops.count.get() > OutlineGradient.MIN_STOPS;
        }

        @Override
        protected void stopPicked(int index)
        {
            UIOutlineGradientColors.this.showStop(index);
        }

        /* A drag is one undo step: what it writes along the way is batched and submitted when the mouse is released */
        @Override
        protected void dragStarted()
        {
            UIOutlineGradientColors.this.beginDrag();
        }

        @Override
        protected void dragEnded()
        {
            UIOutlineGradientColors.this.endDrag();
        }

        @Override
        protected boolean cyclic()
        {
            return true;
        }
    }

    public UIOutlineGradientColors(Host panel)
    {
        this.panel = panel;

        for (int stop = 0; stop < OutlineGradient.MAX_STOPS; stop++)
        {
            int index = stop;
            UIColor color = new UIColor((c) -> this.writeColor(index, c)).withAlpha();
            UITrackpad position = this.panel.trackpad(OutlineGradientStops.paramId(index, 4), (v) -> this.stops.part(index, 4).set(v));

            color.picker.gesture(this::beginPick, this::endPick);
            color.direction(Direction.LEFT);
            color.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("gradient_color"));
            position.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("gradient_position"));
            position.w(64);
            /* The positions run from 0 to 1: a drag of the field moves a color in small steps */
            position.values(0.05D, 0.01D, 0.25D);

            this.colors[stop] = color;
            this.positions[stop] = position;
            UILabel label = UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_COLOR.format(stop + 1), 20);

            /* Centered vertically, so it lines up with the controls of its row */
            label.labelAnchor(0F, 0.5F);
            label.w(46);

            this.colorRows[stop] = UI.row(2, label, color, position);
        }

        this.colorBox.add(this.bar, this.rowBox);
    }

    /** The bar and the picked color, to put in a section of the inspector. */
    public UIElement element()
    {
        return this.colorBox;
    }

    /** @param owner the modifier that holds the colors (the one that is edited and notified) */
    public void bind(Modifier owner, OutlineGradientStops stops)
    {
        this.outline = owner;
        this.stops = stops;
    }

    /** Fills the controls from the modifier, or from the keys at the playhead. */
    public void fillFields()
    {
        if (this.outline == null || this.stops == null)
        {
            return;
        }

        this.suppress = true;

        try
        {
            for (int stop = 0; stop < OutlineGradient.MAX_STOPS; stop++)
            {
                this.colors[stop].setColor(this.rawColor(stop));
                this.positions[stop].setValue(this.panel.read(OutlineGradientStops.paramId(stop, 4), this.stops.part(stop, 4).get()));
            }

        }
        finally
        {
            this.suppress = false;
        }

        this.showStop(this.bar.selected() >= 0 ? this.bar.selected() : PICKED.getOrDefault(this.outline.instanceId.get(), 0));
    }

    /* What the bar shows: the values the tracks have at the playhead (a key, or what a variable gives) */

    private int rawColor(int stop)
    {
        return ModifierColor.pack(
            this.panel.read(OutlineGradientStops.paramId(stop, 0), this.stops.part(stop, 0).get()),
            this.panel.read(OutlineGradientStops.paramId(stop, 1), this.stops.part(stop, 1).get()),
            this.panel.read(OutlineGradientStops.paramId(stop, 2), this.stops.part(stop, 2).get()),
            this.panel.read(OutlineGradientStops.paramId(stop, 3), this.stops.part(stop, 3).get())
        );
    }

    private int color(int stop)
    {
        return this.outline == null || this.stops == null ? 0 : this.rawColor(stop);
    }

    /** The position of a color on the bar: a value past an end comes back at the other, as the gradient does (the colors repeat). */
    private float position(int stop)
    {
        if (this.outline == null || this.stops == null)
        {
            return 0F;
        }

        float value = this.panel.read(OutlineGradientStops.paramId(stop, 4), this.stops.part(stop, 4).get());

        if (!Float.isFinite(value))
        {
            return 0F;
        }

        return value >= 0F && value <= 1F ? value : value - (float) Math.floor(value);
    }

    /** Shows the color and the position of the picked color under the bar, and no other. */
    private void showStop(int stop)
    {
        int count = this.stops == null ? OutlineGradient.MIN_STOPS : this.stops.shown();
        int picked = Math.max(0, Math.min(count - 1, stop));

        if (this.bar.selected() != picked)
        {
            this.bar.select(picked);

            return;
        }

        if (this.outline != null)
        {
            PICKED.put(this.outline.instanceId.get(), picked);
        }

        if (picked == this.shown)
        {
            return;
        }

        this.shown = picked;
        this.rowBox.removeAll();
        this.rowBox.add(this.colorRows[picked]);
        this.panel.relayout();
    }

    /* Edits */

    private void beginDrag()
    {
        ModifierAnimatableSink sink = this.panel.sink();

        this.dragging = true;

        if (sink != null)
        {
            sink.beginEdit();
        }
        else if (this.outline != null)
        {
            this.outline.preNotify();
        }
    }

    private void endDrag()
    {
        ModifierAnimatableSink sink = this.panel.sink();

        if (sink != null)
        {
            /* A no-op when no drag began (a click on a handle) */
            sink.endEdit();
        }
        else if (this.outline != null && this.dragging)
        {
            this.outline.postNotify();
        }

        this.dragging = false;
    }

    private void writePosition(int stop, float position)
    {
        if (this.outline == null || this.stops == null)
        {
            return;
        }

        ModifierAnimatableSink sink = this.panel.sink();

        /* As the trackpad of the position does: a key at the playhead, or the stored value in the form editor */
        if (sink != null)
        {
            sink.writeFloat(OutlineGradientStops.paramId(stop, 4), position);
        }
        else
        {
            this.stops.part(stop, 4).set(position);
        }
    }

    /** Adds a color at a position, with the color the gradient has there. It starts with no keys. */
    private void addColorAt(float position, int argb)
    {
        if (this.outline == null || this.stops == null)
        {
            return;
        }

        int count = this.stops.count.get();

        if (count >= OutlineGradient.MAX_STOPS)
        {
            return;
        }

        int[] sourceOf = this.identity();

        /* The new color starts from its defaults, with no keys */
        sourceOf[count] = -1;
        this.apply(sourceOf, count + 1);

        BaseValue.edit(this.outline, (modifier) ->
        {
            this.stops.setColor(count, argb);
            this.stops.part(count, 4).set(position);
        });

        this.fillFields();
        this.bar.select(count);
    }

    private void remove(int index)
    {
        if (this.outline == null || this.stops == null)
        {
            return;
        }

        int count = this.stops.count.get();

        if (count <= OutlineGradient.MIN_STOPS || index >= count)
        {
            return;
        }

        int[] sourceOf = this.identity();

        /* The colors below move up a place, and the place that is left free starts over */
        for (int stop = index; stop < count - 1; stop++)
        {
            sourceOf[stop] = stop + 1;
        }

        sourceOf[count - 1] = -1;
        this.apply(sourceOf, count - 1);
        this.bar.select(Math.min(index, count - 2));
    }

    private int[] identity()
    {
        int[] sourceOf = new int[OutlineGradient.MAX_STOPS];

        for (int stop = 0; stop < sourceOf.length; stop++)
        {
            sourceOf[stop] = stop;
        }

        return sourceOf;
    }

    /**
     * Rearranges the colors: the keys of the tracks first (one batch for the undo of the timeline) and the stored values with them (one
     * change for the undo of the editor), then the controls are filled again.
     */
    private void apply(int[] sourceOf, int count)
    {
        ModifierAnimatableSink sink = this.panel.sink();
        List<String> targets = new ArrayList<>();
        List<String> sources = new ArrayList<>();

        for (int stop = 0; stop < sourceOf.length; stop++)
        {
            if (sourceOf[stop] == stop)
            {
                continue;
            }

            for (int part = 0; part < OutlineGradientStops.PARTS.length; part++)
            {
                targets.add(OutlineGradientStops.paramId(stop, part));
                sources.add(sourceOf[stop] < 0 ? null : OutlineGradientStops.paramId(sourceOf[stop], part));
            }
        }

        if (sink != null)
        {
            sink.beginEdit();
        }

        try
        {
            if (sink != null)
            {
                sink.remapFloatChannels(targets, sources);
            }

            BaseValue.edit(this.outline, (modifier) -> this.stops.remap(sourceOf, count));
        }
        finally
        {
            if (sink != null)
            {
                sink.endEdit();
            }
        }

        this.fillFields();
    }

    /** A drag over the picker of a stop is one step of the history. */
    private void beginPick()
    {
        if (this.panel.sink() != null)
        {
            this.panel.sink().beginEdit();
        }
    }

    private void endPick()
    {
        if (this.panel.sink() != null)
        {
            this.panel.sink().endEdit();
        }
    }

    private void writeColor(int stop, int argb)
    {
        if (this.suppress || this.outline == null || this.stops == null)
        {
            return;
        }

        ModifierAnimatableSink sink = this.panel.sink();

        if (sink != null)
        {
            this.panel.writeChannels("gradient_" + (stop + 1) + "_", argb);
        }
        else
        {
            this.stops.setColor(stop, argb);
        }
    }

}
