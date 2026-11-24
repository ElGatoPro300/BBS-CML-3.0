package mchorse.bbs_mod.modifiers.types.outlinegeometry;

import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryModifier;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * The grid of the translation, the rotation and the pivot of a gradient or of a rainbow over the model: three rows of three trackpads (x, y,
 * z), each with the color of its axis, keyed through the sink of the timeline like the rest of the panel. The parameters are the nine ids in
 * the order translation, rotation, pivot.
 */
final class UIOutlineTransformGrid
{
    private static final String[] ROWS = {"translation", "rotation", "pivot"};
    private static final int[] AXES = {Colors.RED, Colors.GREEN, Colors.BLUE};

    private final UIOutlineGeometryModifierPanel panel;
    private final String[] params;
    private final UITrackpad[] pads;

    private OutlineGeometryModifier outline;

    /**
     * @param params    the nine ids of the parameters
     * @param tipPrefix the start of the ids of the tips of the rows ({@code <prefix>_translation}, ...)
     */
    UIOutlineTransformGrid(UIOutlineGeometryModifierPanel panel, String[] params, String tipPrefix)
    {
        this.panel = panel;
        this.params = params;
        this.pads = new UITrackpad[params.length];

        for (int i = 0; i < params.length; i++)
        {
            String param = params[i];

            this.pads[i] = panel.floatTrackpad(param, (m, v) -> ((ValueFloat) m.get(param)).set(v));
            this.pads[i].textbox.setColor(AXES[i % 3]);
            this.pads[i].tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_TIP.get(tipPrefix + "_" + ROWS[i / 3]));
        }
    }

    /** The three rows, each with its title above its three trackpads. */
    UIElement[] rows()
    {
        UIElement[] rows = new UIElement[ROWS.length];

        for (int row = 0; row < ROWS.length; row++)
        {
            rows[row] = UI.column(2,
                UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_GEOMETRY_GRADIENT_ROW.get(ROWS[row])),
                UI.row(2, this.pads[row * 3], this.pads[row * 3 + 1], this.pads[row * 3 + 2])
            );
        }

        return rows;
    }

    void bind(OutlineGeometryModifier outline)
    {
        this.outline = outline;
    }

    /** Fills the trackpads from the modifier, or from the keys at the playhead. */
    void fill()
    {
        if (this.outline == null)
        {
            return;
        }

        for (int i = 0; i < this.params.length; i++)
        {
            this.pads[i].setValue(this.panel.read(this.params[i], ((ValueFloat) this.outline.get(this.params[i])).get()));
        }
    }
}
