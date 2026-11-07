package mchorse.bbs_mod.modifiers.types.outlinegeometry;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryModifier;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGradient;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierAnimatableSink;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

import java.util.ArrayList;
import java.util.List;

/**
 * The Gradient section of the inspector of an Outline (Geometry): the list of colors (each with its position, and the buttons that move it up
 * or down and remove it), the button that adds one, the scale, and the translation, rotation and pivot of the gradient. The colors, the
 * positions, the scale and the transform are keyed through the sink of the timeline like the rest of the panel; the number of colors is stored.
 * Moving or removing a color takes its keys with it, as one undo step: the tracks of the colors are by place in the list, so the keys of the
 * tracks are given to the places they move to.
 */
final class UIOutlineGradientEditor
{
    private static final int ICON = 20;

    private final UIOutlineGeometryModifierPanel panel;
    private final UITrackpad scale;
    private final UIIcon add;
    private final UIColor[] colors = new UIColor[OutlineGradient.MAX_STOPS];
    private final UITrackpad[] positions = new UITrackpad[OutlineGradient.MAX_STOPS];
    private final UIIcon[] ups = new UIIcon[OutlineGradient.MAX_STOPS];
    private final UIIcon[] downs = new UIIcon[OutlineGradient.MAX_STOPS];
    private final UIIcon[] removes = new UIIcon[OutlineGradient.MAX_STOPS];
    private final UIElement[] colorRows = new UIElement[OutlineGradient.MAX_STOPS];
    private final UIOutlineTransformGrid grid;
    private final UIElement colorBox = UI.column(2);

    private OutlineGeometryModifier outline;
    private boolean suppress;
    private int shown = -1;

    UIOutlineGradientEditor(UIOutlineGeometryModifierPanel panel)
    {
        this.panel = panel;

        /* No upper bound on the control (it would be a slider): the style takes the scale to its range */
        this.scale = panel.floatTrackpad(OutlineGeometryModifier.GRADIENT_SCALE, (m, v) -> m.gradientScale.set(v));
        this.scale.limit(OutlineGradient.MIN_CYCLES);
        this.scale.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("gradient_scale"));
        this.grid = new UIOutlineTransformGrid(panel, OutlineGeometryModifier.GRADIENT_TRANSFORM, "gradient");

        this.add = new UIIcon(Icons.ADD, (b) -> this.addColor());
        this.add.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_ADD);
        this.add.wh(ICON, ICON);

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

            this.colors[stop] = color;
            this.positions[stop] = position;
            this.ups[stop] = this.icon(Icons.MOVE_UP, UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_UP, () -> this.move(index, -1));
            this.downs[stop] = this.icon(Icons.MOVE_DOWN, UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_DOWN, () -> this.move(index, 1));
            this.removes[stop] = this.icon(Icons.REMOVE, UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_REMOVE, () -> this.remove(index));
            this.colorRows[stop] = UI.row(2,
                UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_COLOR.format(stop + 1), ICON).w(46),
                color, position, this.ups[stop], this.downs[stop], this.removes[stop]
            );
        }
    }

    private UIIcon icon(Icon icon, IKey tooltip, Runnable action)
    {
        UIIcon button = new UIIcon(icon, (b) -> action.run());

        button.tooltip(tooltip);
        button.wh(ICON, ICON);

        return button;
    }

    /** The section of the inspector: the colors, the button that adds one, the scale and the grid of the transform. */
    UIElement section()
    {
        UIElement[] grid = this.grid.rows();
        UIElement[] rows = new UIElement[3 + grid.length];

        rows[0] = this.colorBox;
        rows[1] = UI.row(0, new UIElement(), this.add);
        rows[2] = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_ROW.get("scale"), this.scale);
        System.arraycopy(grid, 0, rows, 3, grid.length);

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
                this.colors[stop].setColor(UIOutlineGeometryModifierPanel.pack(
                    this.panel.read(OutlineGeometryModifier.gradientParamId(stop, 0), this.outline.gradientPart(stop, 0).get()),
                    this.panel.read(OutlineGeometryModifier.gradientParamId(stop, 1), this.outline.gradientPart(stop, 1).get()),
                    this.panel.read(OutlineGeometryModifier.gradientParamId(stop, 2), this.outline.gradientPart(stop, 2).get()),
                    this.panel.read(OutlineGeometryModifier.gradientParamId(stop, 3), this.outline.gradientPart(stop, 3).get())
                ));
                this.positions[stop].setValue(this.panel.read(OutlineGeometryModifier.gradientParamId(stop, 4), this.outline.gradientPart(stop, 4).get()));
            }

            this.scale.setValue(this.panel.read(OutlineGeometryModifier.GRADIENT_SCALE, this.outline.gradientScale.get()));
            this.grid.fill();
        }
        finally
        {
            this.suppress = false;
        }

        this.rebuildRows();
    }

    /** Shows the rows of the colors the gradient has, and no more, with the buttons that can be used. */
    private void rebuildRows()
    {
        int count = this.outline == null ? OutlineGradient.MIN_STOPS : this.outline.gradientCount.get();

        for (int stop = 0; stop < OutlineGradient.MAX_STOPS; stop++)
        {
            this.ups[stop].setEnabled(stop > 0);
            this.downs[stop].setEnabled(stop < count - 1);
            this.removes[stop].setEnabled(count > OutlineGradient.MIN_STOPS);
        }

        this.add.setEnabled(count < OutlineGradient.MAX_STOPS);

        if (count == this.shown)
        {
            return;
        }

        this.shown = count;
        this.colorBox.removeAll();

        for (int stop = 0; stop < count; stop++)
        {
            this.colorBox.add(this.colorRows[stop]);
        }

        this.panel.relayout();
    }

    private void addColor()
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
    }

    private void move(int index, int direction)
    {
        if (this.outline == null)
        {
            return;
        }

        int other = index + direction;
        int count = this.outline.gradientCount.get();

        if (other < 0 || other >= count)
        {
            return;
        }

        int[] sourceOf = this.identity();

        sourceOf[index] = other;
        sourceOf[other] = index;
        this.apply(sourceOf, count);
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
