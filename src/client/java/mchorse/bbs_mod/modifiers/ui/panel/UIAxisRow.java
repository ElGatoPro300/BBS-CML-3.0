package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;

import java.util.List;
import java.util.function.Consumer;

/** The X, Y and Z of a size in one row. With Space held while one of them is dragged, all three take its value, as in the scale row of a transform. */
public class UIAxisRow extends UIElement
{
    private final List<UITrackpad> axes;

    /** @param x fields that already have what they do with a value, as the row goes after it */
    public UIAxisRow(UITrackpad x, UITrackpad y, UITrackpad z)
    {
        this.axes = List.of(x, y, z);

        ModifierAxisFields.tint(x, y, z);

        for (UITrackpad axis : this.axes)
        {
            Consumer<Double> own = axis.callback;

            axis.callback = (value) ->
            {
                own.accept(value);
                this.follow(axis);
            };
        }

        this.row(2).height(UIConstants.CONTROL_HEIGHT);
        this.add(x, y, z);
    }

    /** The others are not dragged, so they lead nothing in turn. */
    private void follow(UITrackpad dragged)
    {
        if (!dragged.isDragging() || !Window.isKeyPressed(InputCodes.KEY_SPACE))
        {
            return;
        }

        double value = dragged.getValue();

        for (UITrackpad axis : this.axes)
        {
            if (axis != dragged)
            {
                axis.setValueAndNotify(value);
            }
        }
    }

    /** Space plays the film too: it does not while it is used here. */
    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        if (context.isHeld(InputCodes.KEY_SPACE) && this.axes.stream().anyMatch(UITrackpad::isDragging))
        {
            return true;
        }

        return super.subKeyPressed(context);
    }
}
