package mchorse.bbs_mod.modifiers.types.outlinegeometry;

import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryModifier;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;
import mchorse.bbs_mod.modifiers.types.outlinegradient.UIOutlineGradientColors;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierAnimatableSink;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;

import java.util.function.Consumer;

/**
 * The Gradient section of the inspector of an Outline (Geometry): the colors (the editor shared with the Outline (Visual), {@link UIOutlineGradientColors}),
 * the scale, and the translation, rotation and pivot of the gradient. All of it is keyed through the sink of the timeline like the rest of the panel.
 */
final class UIOutlineGradientEditor
{
    private final UITrackpad scale;
    private final UIOutlineTransformGrid grid;
    private final UIOutlineGradientColors colors;
    private final UIOutlineGeometryModifierPanel panel;

    private OutlineGeometryModifier outline;

    UIOutlineGradientEditor(UIOutlineGeometryModifierPanel panel)
    {
        this.panel = panel;

        /* No upper bound on the control (it would be a slider): the style takes the scale to its range */
        this.scale = panel.floatTrackpad(OutlineGeometryModifier.GRADIENT_SCALE, (m, v) -> m.gradientScale.set(v));
        this.scale.limit(OutlineGradient.MIN_CYCLES);
        this.scale.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get("gradient_scale"));
        this.grid = new UIOutlineTransformGrid(panel, OutlineGeometryModifier.GRADIENT_TRANSFORM, "gradient");
        this.colors = new UIOutlineGradientColors(new UIOutlineGradientColors.Host()
        {
            @Override
            public UITrackpad trackpad(String param, Consumer<Float> stored)
            {
                return panel.floatTrackpad(param, (m, v) -> stored.accept(v));
            }

            @Override
            public float read(String param, float stored)
            {
                return panel.read(param, stored);
            }

            @Override
            public ModifierAnimatableSink sink()
            {
                return panel.sink();
            }

            @Override
            public void relayout()
            {
                panel.relayout();
            }

            @Override
            public void writeChannels(String prefix, int argb)
            {
                panel.writeChannels(prefix, argb);
            }
        });
    }

    /** The section of the inspector: the bar, the picked color, the scale and the grid of the transform. */
    UIElement section()
    {
        UIElement[] grid = this.grid.rows();
        UIElement[] rows = new UIElement[2 + grid.length];

        rows[0] = this.colors.element();
        rows[1] = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_ROW.get("scale"), this.scale);
        System.arraycopy(grid, 0, rows, 2, grid.length);

        return UIModifierSections.section("outline_geometry.gradient", UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_SECTION, false, rows);
    }

    void bind(OutlineGeometryModifier outline)
    {
        this.outline = outline;
        this.grid.bind(outline);
        this.colors.bind(outline, outline.gradientStops);
    }

    /** Fills the controls from the modifier, or from the keys at the playhead. */
    void fillFields()
    {
        if (this.outline == null)
        {
            return;
        }

        this.colors.fillFields();
        this.scale.setValue(this.panel.read(OutlineGeometryModifier.GRADIENT_SCALE, this.outline.gradientScale.get()));
        this.grid.fill();
    }
}
