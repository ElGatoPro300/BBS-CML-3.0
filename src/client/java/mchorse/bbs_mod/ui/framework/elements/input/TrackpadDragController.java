package mchorse.bbs_mod.ui.framework.elements.input;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.mixin.client.MouseAccessor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.Timer;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.Minecraft;

/**
 * Handles infinite cursor-wrapping relative value dragging for {@link UITrackpad}.
 */
final class TrackpadDragController
{
    private final UITrackpad trackpad;
    private final Timer changed = new Timer(30);
    private int shiftX;

    TrackpadDragController(UITrackpad trackpad)
    {
        this.trackpad = trackpad;
    }

    void resetShift()
    {
        this.shiftX = 0;
    }

    void updateRelativeDrag(UIContext context, int initialX, int initialY, double lastValue, boolean expressionActive)
    {
        Minecraft mc = Minecraft.getInstance();
        int ww = mc.getWindow().getScreenWidth();
        double factor = Math.ceil(ww / (double) context.menu.width);
        int mouseX = context.globalX(context.mouseX);

        if (this.changed.isTime())
        {
            final int border = 5;
            final int borderPadding = border + 1;
            boolean stop = false;

            if (mouseX <= border)
            {
                Window.moveCursor(ww - (int) (factor * borderPadding), (int) ((MouseAccessor) mc.mouseHandler).bbs$getY());

                this.shiftX -= context.menu.width - borderPadding * 2;
                this.changed.mark();
                stop = true;
            }
            else if (mouseX >= context.menu.width - border)
            {
                Window.moveCursor((int) (factor * borderPadding), (int) ((MouseAccessor) mc.mouseHandler).bbs$getY());

                this.shiftX += context.menu.width - borderPadding * 2;
                this.changed.mark();
                stop = true;
            }

            if (!stop)
            {
                if (this.trackpad.isFocused())
                {
                    context.unfocus();
                }

                int dx = (this.shiftX + context.mouseX) - initialX;

                if (dx != 0)
                {
                    double value = this.trackpad.getValueModifier();
                    double diff = (Math.abs(dx) - 3) * value;
                    double newValue = lastValue + (dx < 0 ? -diff : diff);

                    newValue = diff < 0 ? lastValue : newValue;

                    if (this.trackpad.getValue() != newValue)
                    {
                        if (this.trackpad.delayedInput && !expressionActive)
                        {
                            this.trackpad.setValue(newValue);
                        }
                        else
                        {
                            this.trackpad.setValueAndNotify(newValue);
                        }
                    }
                }
            }
        }

        context.batcher.outlineCenter(initialX, initialY, 4, Colors.WHITE);
    }
}
