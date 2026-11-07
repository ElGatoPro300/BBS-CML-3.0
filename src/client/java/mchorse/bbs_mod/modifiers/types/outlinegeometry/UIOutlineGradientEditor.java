package mchorse.bbs_mod.modifiers.types.outlinegeometry;

import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryModifier;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGradient;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierAnimatableSink;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.Direction;

/**
 * The Gradient section of the inspector of an Outline (Geometry): how many colors the gradient has, each color with its position, the
 * scale, and the translation, rotation and pivot of the gradient. The color rows are rebuilt to as many as the gradient has. Like the rest
 * of the panel, the colors, the positions, the scale and the transform are keyed through the sink of the timeline, and the count is a stored
 * value.
 */
final class UIOutlineGradientEditor
{
    private final UIOutlineGeometryModifierPanel panel;
    private final UITrackpad count;
    private final UITrackpad scale;
    private final UIColor[] colors = new UIColor[OutlineGradient.MAX_STOPS];
    private final UITrackpad[] positions = new UITrackpad[OutlineGradient.MAX_STOPS];
    private final UIElement[] colorRows = new UIElement[OutlineGradient.MAX_STOPS];
    private final UIOutlineTransformGrid grid;
    private final UIElement colorBox = UI.column(2);

    private OutlineGeometryModifier outline;
    private boolean suppress;
    private int shown = -1;

    UIOutlineGradientEditor(UIOutlineGeometryModifierPanel panel)
    {
        this.panel = panel;
        this.count = new UITrackpad((v) ->
        {
            if (this.outline != null && !this.suppress)
            {
                this.outline.gradientCount.set(v.intValue());
                this.rebuildRows();
            }
        });
        this.count.limit(OutlineGradient.MIN_STOPS, OutlineGradient.MAX_STOPS, true);
        this.count.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("gradient_count"));

        /* The scale never reaches zero, so the colors cannot repeat without end */
        this.scale = panel.floatTrackpad(OutlineGeometryModifier.GRADIENT_SCALE, (m, v) -> m.gradientScale.set(v));
        this.scale.limit(OutlineGradient.MIN_CYCLES, OutlineGradient.MAX_CYCLES);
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
            position.limit(0D, 1D);
            position.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("gradient_position"));

            this.colors[stop] = color;
            this.positions[stop] = position;
            this.colorRows[stop] = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_COLOR.format(stop + 1), UI.row(2, color, position));
        }
    }

    /** The section of the inspector: the count, the colors, the scale and the grid of the transform. */
    UIElement section()
    {
        UIElement[] grid = this.grid.rows();
        UIElement[] rows = new UIElement[3 + grid.length];

        rows[0] = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_COUNT, this.count);
        rows[1] = this.colorBox;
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
            this.count.setValue(this.outline.gradientCount.get());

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

    /** Shows the rows of the colors the gradient has, and no more. */
    private void rebuildRows()
    {
        int count = this.outline == null ? OutlineGradient.MIN_STOPS : this.outline.gradientCount.get();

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
