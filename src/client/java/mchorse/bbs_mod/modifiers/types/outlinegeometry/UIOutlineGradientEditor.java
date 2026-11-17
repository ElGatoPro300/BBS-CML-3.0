package mchorse.bbs_mod.modifiers.types.outlinegeometry;

import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryModifier;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGradient;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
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

/**
 * The Gradient section of the inspector of an Outline (Geometry): a bar that shows the gradient with its colors as handles (drag one to move
 * it; right click adds a color at the mouse or removes the picked one), the color and the position of the picked color, the scale, and the
 * translation, rotation and pivot of the gradient. The colors, the positions, the scale and the transform are keyed through the sink of the
 * timeline like the rest of the panel, and a track driven by a variable shows the value it has at the playhead; the number of colors is
 * stored. Removing a color takes its keys with it, as one undo step: the tracks of the colors are by place in the list, so the keys of the
 * tracks are given to the places they move to. The order of the colors in the list does not matter, since they are used by position.
 */
final class UIOutlineGradientEditor
{
    /**
     * The color that was picked on each modifier, kept while the game runs: a write to a track rebuilds the panel (and with it this
     * editor), which would otherwise pick the first color again.
     */
    private static final Map<String, Integer> PICKED = new HashMap<>();

    private final UIOutlineGeometryModifierPanel panel;
    private final UITrackpad scale;
    private final UIColor[] colors = new UIColor[OutlineGradient.MAX_STOPS];
    private final UITrackpad[] positions = new UITrackpad[OutlineGradient.MAX_STOPS];
    private final UIElement[] colorRows = new UIElement[OutlineGradient.MAX_STOPS];
    private final UIOutlineTransformGrid grid;
    private final Bar bar = new Bar();
    private final UIElement rowBox = UI.column(2);
    private final UIElement colorBox = UI.column(2);

    private OutlineGeometryModifier outline;
    private boolean suppress;
    private boolean dragging;
    private int shown = -1;

    /** The bar of the gradient: its colors and positions are the ones the tracks have at the playhead. */
    private final class Bar extends UIGradientBar
    {
        @Override
        protected int stopCount()
        {
            return UIOutlineGradientEditor.this.outline == null ? 0 : Math.max(OutlineGradient.MIN_STOPS, Math.min(OutlineGradient.MAX_STOPS, UIOutlineGradientEditor.this.outline.gradientCount.get()));
        }

        @Override
        protected int stopColor(int index)
        {
            return UIOutlineGradientEditor.this.color(index);
        }

        @Override
        protected float stopPosition(int index)
        {
            return UIOutlineGradientEditor.this.position(index);
        }

        @Override
        protected float range()
        {
            return 1F;
        }

        @Override
        protected int moveStop(int index, float position)
        {
            UIOutlineGradientEditor.this.writePosition(index, position);
            UIOutlineGradientEditor.this.positions[index].setValue(position);

            return index;
        }

        @Override
        protected void addStop(float position)
        {
            UIOutlineGradientEditor.this.addColorAt(position, this.colorAt(position));
        }

        @Override
        protected void removeStop(int index)
        {
            UIOutlineGradientEditor.this.remove(index);
        }

        @Override
        protected boolean canRemove()
        {
            return UIOutlineGradientEditor.this.outline != null && UIOutlineGradientEditor.this.outline.gradientCount.get() > OutlineGradient.MIN_STOPS;
        }

        @Override
        protected void stopPicked(int index)
        {
            UIOutlineGradientEditor.this.showStop(index);
        }

        /* A drag is one undo step: what it writes along the way is batched and submitted when the mouse is released */
        @Override
        protected void dragStarted()
        {
            UIOutlineGradientEditor.this.beginDrag();
        }

        @Override
        protected void dragEnded()
        {
            UIOutlineGradientEditor.this.endDrag();
        }

        @Override
        protected boolean cyclic()
        {
            return true;
        }
    }

    UIOutlineGradientEditor(UIOutlineGeometryModifierPanel panel)
    {
        this.panel = panel;

        /* No upper bound on the control (it would be a slider): the style takes the scale to its range */
        this.scale = panel.floatTrackpad(OutlineGeometryModifier.GRADIENT_SCALE, (m, v) -> m.gradientScale.set(v));
        this.scale.limit(OutlineGradient.MIN_CYCLES);
        this.scale.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("gradient_scale"));
        this.grid = new UIOutlineTransformGrid(panel, OutlineGeometryModifier.GRADIENT_TRANSFORM, "gradient");

        for (int stop = 0; stop < OutlineGradient.MAX_STOPS; stop++)
        {
            int index = stop;
            UIColor color = new UIColor((c) -> this.writeColor(index, c)).withAlpha();
            UITrackpad position = this.panel.floatTrackpad(
                OutlineGeometryModifier.gradientParamId(index, 4), (m, v) -> m.gradientPart(index, 4).set(v)
            );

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

    /** The section of the inspector: the bar, the picked color, the scale and the grid of the transform. */
    UIElement section()
    {
        UIElement[] grid = this.grid.rows();
        UIElement[] rows = new UIElement[2 + grid.length];

        rows[0] = this.colorBox;
        rows[1] = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_ROW.get("scale"), this.scale);
        System.arraycopy(grid, 0, rows, 2, grid.length);

        return UIModifierSections.section("outline_geometry.gradient", UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_SECTION, false, rows);
    }

    void bind(OutlineGeometryModifier outline)
    {
        this.outline = outline;
        this.grid.bind(outline);
    }

    /** Fills the controls from the modifier, or from the keys at the playhead. */
    void fillFields()
    {
        if (this.outline == null)
        {
            return;
        }

        this.suppress = true;

        try
        {
            for (int stop = 0; stop < OutlineGradient.MAX_STOPS; stop++)
            {
                this.colors[stop].setColor(this.rawColor(stop));
                this.positions[stop].setValue(this.panel.read(OutlineGeometryModifier.gradientParamId(stop, 4), this.outline.gradientPart(stop, 4).get()));
            }

            this.scale.setValue(this.panel.read(OutlineGeometryModifier.GRADIENT_SCALE, this.outline.gradientScale.get()));
            this.grid.fill();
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
        return UIOutlineGeometryModifierPanel.pack(
            this.panel.read(OutlineGeometryModifier.gradientParamId(stop, 0), this.outline.gradientPart(stop, 0).get()),
            this.panel.read(OutlineGeometryModifier.gradientParamId(stop, 1), this.outline.gradientPart(stop, 1).get()),
            this.panel.read(OutlineGeometryModifier.gradientParamId(stop, 2), this.outline.gradientPart(stop, 2).get()),
            this.panel.read(OutlineGeometryModifier.gradientParamId(stop, 3), this.outline.gradientPart(stop, 3).get())
        );
    }

    private int color(int stop)
    {
        return this.outline == null ? 0 : this.rawColor(stop);
    }

    /** The position of a color on the bar: a value past an end comes back at the other, as the gradient does (the colors repeat). */
    private float position(int stop)
    {
        if (this.outline == null)
        {
            return 0F;
        }

        float value = this.panel.read(OutlineGeometryModifier.gradientParamId(stop, 4), this.outline.gradientPart(stop, 4).get());

        if (!Float.isFinite(value))
        {
            return 0F;
        }

        return value >= 0F && value <= 1F ? value : value - (float) Math.floor(value);
    }

    /** Shows the color and the position of the picked color under the bar, and no other. */
    private void showStop(int stop)
    {
        int count = this.outline == null ? OutlineGradient.MIN_STOPS : this.outline.gradientCount.get();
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
        if (this.outline == null)
        {
            return;
        }

        ModifierAnimatableSink sink = this.panel.sink();

        /* As the trackpad of the position does: a key at the playhead, or the stored value in the form editor */
        if (sink != null)
        {
            sink.writeFloat(OutlineGeometryModifier.gradientParamId(stop, 4), position);
        }
        else
        {
            this.outline.gradientPart(stop, 4).set(position);
        }
    }

    /** Adds a color at a position, with the color the gradient has there. It starts with no keys. */
    private void addColorAt(float position, int argb)
    {
        if (this.outline == null)
        {
            return;
        }

        int count = this.outline.gradientCount.get();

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
            modifier.setGradientColor(count, argb);
            modifier.gradientPart(count, 4).set(position);
        });

        this.fillFields();
        this.bar.select(count);
    }

    private void remove(int index)
    {
        if (this.outline == null)
        {
            return;
        }

        int count = this.outline.gradientCount.get();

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

            for (int part = 0; part < OutlineGeometryModifier.GRADIENT_PARTS.length; part++)
            {
                targets.add(OutlineGeometryModifier.gradientParamId(stop, part));
                sources.add(sourceOf[stop] < 0 ? null : OutlineGeometryModifier.gradientParamId(sourceOf[stop], part));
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

            BaseValue.edit(this.outline, (modifier) -> modifier.remapGradientStops(sourceOf, count));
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

    private void writeColor(int stop, int argb)
    {
        if (this.suppress || this.outline == null)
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
            this.outline.setGradientColor(stop, argb);
        }
    }
}
