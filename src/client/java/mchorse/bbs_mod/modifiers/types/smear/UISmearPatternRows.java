package mchorse.bbs_mod.modifiers.types.smear;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.smear.SmearModifier;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierAxisFields;
import mchorse.bbs_mod.modifiers.ui.panel.UIAxisRow;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.ToDoubleFunction;

/** The rows of the pattern of the dissolve: a grid as the one of a transform (position, rotation and scale, on X, Y and Z), and how far its rows slide along each axis. */
final class UISmearPatternRows
{
    private static final int POSITION = 0;
    private static final int ROTATION = 3;
    private static final int SCALE = 6;
    private static final int STAGGER = 9;

    /** In the order of {@link SmearModifier#PATTERN_PARAMS}. */
    private final UITrackpad[] pads = new UITrackpad[SmearModifier.PATTERN_PARAMS.size()];
    private final List<UIElement> grid;
    private final List<UIElement> stagger;

    /** An icon that only says what its row is. */
    private static UIIcon mark(Icon icon)
    {
        UIIcon mark = new UIIcon(icon, null);

        mark.wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);
        mark.disabledColor = Colors.WHITE;
        mark.setEnabled(false);

        return mark;
    }

    /** @param pad makes the field of a keyed parameter, with a tip */
    UISmearPatternRows(BiFunction<String, IKey, UITrackpad> pad)
    {
        for (int i = 0; i < this.pads.length; i++)
        {
            String param = SmearModifier.PATTERN_PARAMS.get(i);

            /* The three axes of a row have the same tip */
            this.pads[i] = pad.apply(param, SmearLabels.tip(param.substring(0, param.lastIndexOf('_'))));
            ModifierAxisFields.tint(this.pads[i], i % 3);
        }

        for (int i = 0; i < 3; i++)
        {
            this.pads[ROTATION + i].degrees();
            this.pads[SCALE + i].limit(SmearModifier.MIN_PATTERN_SCALE, SmearModifier.MAX_PATTERN_SCALE).withoutSlider();
        }

        UILabel title = UI.label(SmearLabels.own("dissolve_pattern"));
        UIElement scale = this.together(SCALE);

        title.tooltip(SmearLabels.tip("dissolve_pattern"), Direction.BOTTOM);
        scale.prepend(mark(Icons.SCALE));

        this.grid = List.of(title, this.row(Icons.ALL_DIRECTIONS, POSITION), this.row(Icons.REFRESH, ROTATION), scale);
        this.stagger = List.of(UI.label(SmearLabels.own("dissolve_stagger")), this.together(STAGGER));
    }

    private UIElement row(Icon icon, int first)
    {
        return UI.row(2, 0, UIConstants.CONTROL_HEIGHT, mark(icon), this.pads[first], this.pads[first + 1], this.pads[first + 2]);
    }

    /** A row whose three values can be changed at once. */
    private UIElement together(int first)
    {
        return new UIAxisRow(this.pads[first], this.pads[first + 1], this.pads[first + 2]);
    }

    List<UIElement> grid()
    {
        return this.grid;
    }

    /** They go after the switch of the automatic one. */
    List<UIElement> stagger()
    {
        return this.stagger;
    }

    /** @param value gives the one a parameter has now */
    void fill(ToDoubleFunction<String> value)
    {
        for (int i = 0; i < this.pads.length; i++)
        {
            this.pads[i].setValue(value.applyAsDouble(SmearModifier.PATTERN_PARAMS.get(i)));
        }
    }
}
