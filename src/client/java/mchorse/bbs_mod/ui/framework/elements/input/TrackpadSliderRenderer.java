package mchorse.bbs_mod.ui.framework.elements.input;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UISurfaceControl;
import mchorse.bbs_mod.ui.framework.elements.input.text.highlighting.SyntaxLine;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.animation.Easing;
import mchorse.bbs_mod.ui.utils.animation.UIAnimations;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.interps.Lerps;

/**
 * Renders slider and trackpad visuals, knob glide easing, and increment chevrons
 * for {@link UITrackpad}.
 */
final class TrackpadSliderRenderer
{
    static final int SLIDER_VALUE_W = 36;

    private static final int CHEVRON_W = 4;
    private static final int CHEVRON_H = 7;

    private static final int SLIDER_INSET = 3;
    private static final int SLIDER_SHADOW_OFFSET = 1;
    private static final int SLIDER_VALUE_PADDING = 3;
    private static final int SLIDER_VALUE_BG = Colors.A100 | 0x0a0a0e;
    private static final int SLIDER_GAP = 5;
    private static final int SLIDER_TRACK_H = 3;
    private static final long SLIDER_GLIDE_MS = 140L;
    private static final int EXPRESSION_PADDING = 4;
    private static final int EXPRESSION_COLOR = 0xff7fd8ff;
    private static final int SLIDER_TRACK_EMPTY = 0x444444;

    private final UITrackpad trackpad;
    private boolean fine;
    private int fineX;
    private double fineFrom;
    private double glideFrom;
    private long glideAt;

    TrackpadSliderRenderer(UITrackpad trackpad)
    {
        this.trackpad = trackpad;
    }

    void startGlide(double currentValue)
    {
        this.glideFrom = this.getGlidedValue(currentValue);
        this.glideAt = System.currentTimeMillis();
    }

    double getGlidedValue(double currentValue)
    {
        if (!UIAnimations.isEnabled() || this.glideAt == 0L)
        {
            this.glideAt = 0L;

            return currentValue;
        }

        float t = (System.currentTimeMillis() - this.glideAt) / (float) SLIDER_GLIDE_MS;

        if (t >= 1F)
        {
            this.glideAt = 0L;

            return currentValue;
        }

        return Lerps.lerp(this.glideFrom, currentValue, Easing.EASE_OUT_CUBIC.ease(t));
    }

    boolean isOverSliderValue(UIContext context)
    {
        return context.mouseX < this.trackpad.area.x + SLIDER_VALUE_W;
    }

    void startDrag()
    {
        this.fine = false;
    }

    /** With Alt the value goes from where it is, little by little, and not to where the cursor is; it stays so until the button is let go, or the value would jump to the cursor. */
    private double getFineValue(UIContext context)
    {
        if (!this.fine)
        {
            this.fine = true;
            this.fineX = context.mouseX;
            this.fineFrom = this.trackpad.getValue();
        }

        return MathUtils.clamp(this.fineFrom + (context.mouseX - this.fineX) * this.trackpad.getFineSliderStep(), this.trackpad.min, this.trackpad.max);
    }

    void applySliderValue(UIContext context)
    {
        int knob = this.getKnobSize();
        int span = this.getTrackW() - knob;
        double range = this.trackpad.max - this.trackpad.min;
        double factor = span <= 0 ? 0D
            : MathUtils.clamp((context.mouseX - this.getTrackX() - knob / 2) / (double) span, 0D, 1D);
        double newValue = this.trackpad.min + factor * range;

        if (this.trackpad.integer)
        {
            newValue = (int) newValue;
        }
        else if (this.fine || Window.isAltPressed())
        {
            newValue = this.getFineValue(context);
        }
        else if (this.trackpad.sliderStep > 0D)
        {
            newValue = this.trackpad.min + Math.round((newValue - this.trackpad.min) / this.trackpad.sliderStep) * this.trackpad.sliderStep;
            newValue = MathUtils.clamp(newValue, this.trackpad.min, this.trackpad.max);
        }

        if (this.trackpad.getValue() != newValue)
        {
            if (this.trackpad.delayedInput)
            {
                this.trackpad.setValue(newValue);
            }
            else
            {
                this.trackpad.dragTo(context, newValue);
            }
        }
    }

    void renderSlider(UIContext context, int x, int y, int w, int h)
    {
        if (this.trackpad.textbox.isFocused())
        {
            this.trackpad.textbox.render(context);
        }
        else
        {
            FontRenderer font = context.batcher.getFont();
            String label = font.limitToWidth(
                this.trackpad.forcedLabel == null ? UITrackpad.format(this.trackpad.getValue()) : this.trackpad.forcedLabel.get(),
                SLIDER_VALUE_W - SLIDER_VALUE_PADDING * 2);

            context.batcher.box(x, y, x + SLIDER_VALUE_W, y + h, SLIDER_VALUE_BG);
            context.batcher.text(label, x + (SLIDER_VALUE_W - font.getWidth(label)) / 2,
                this.trackpad.area.my() - font.getHeight() / 2, this.trackpad.textbox.getColor());
        }

        int trackX = this.getTrackX();
        int trackW = this.getTrackW();
        int trackY = this.trackpad.area.my() - SLIDER_TRACK_H / 2;
        int trackB = trackY + SLIDER_TRACK_H;
        int knob = this.getKnobSize();

        double range = this.trackpad.max - this.trackpad.min;
        double factor = range <= 0 ? 0 : MathUtils.clamp((this.getGlidedValue(this.trackpad.getValue()) - this.trackpad.min) / range, 0D, 1D);
        int knobX = trackX + (int) (factor * (trackW - knob));

        context.batcher.box(trackX + SLIDER_SHADOW_OFFSET, trackY + SLIDER_SHADOW_OFFSET,
            trackX + trackW + SLIDER_SHADOW_OFFSET, trackB + SLIDER_SHADOW_OFFSET, Colors.A50);
        context.batcher.box(trackX, trackY, trackX + trackW, trackB, Colors.A100 | SLIDER_TRACK_EMPTY);

        if (knobX > trackX)
        {
            int c1 = BBSSettings.primaryColor(Colors.A100);
            int c2 = BBSSettings.secondaryColor(Colors.A100);

            context.batcher.gradientHBox(trackX, trackY, knobX, trackB, c1, c2);
        }

        int knobY = y + SLIDER_INSET;
        int knobB = y + h - SLIDER_INSET;

        context.batcher.box(knobX + SLIDER_SHADOW_OFFSET, knobY + SLIDER_SHADOW_OFFSET,
            knobX + knob + SLIDER_SHADOW_OFFSET, knobB + SLIDER_SHADOW_OFFSET, Colors.A50);
        context.batcher.box(knobX, knobY, knobX + knob, knobB, Colors.WHITE);
    }

    void renderTrackpadBody(
        UIContext context,
        int x,
        int y,
        int w,
        int h,
        boolean dragging,
        boolean hover,
        int initialX,
        Area plusOne,
        Area minusOne,
        TrackpadExpressionSupport expressionSupport
    )
    {
        int padding = 0;

        UISurfaceControl.renderInput(context, x, y, x + w, y + h, false, hover, true);

        if (dragging)
        {
            int c1 = BBSSettings.primaryColor(Colors.A100);
            int c2 = BBSSettings.secondaryColor(Colors.A100);
            int fx = MathUtils.clamp(context.mouseX, this.trackpad.area.x + padding, this.trackpad.area.ex() - padding);
            int minX = Math.min(fx, initialX);
            int maxX = Math.max(fx, initialX);

            context.batcher.gradientHBox(minX, this.trackpad.area.y + padding, maxX, this.trackpad.area.ey() - padding, c1, c2);
        }

        FontRenderer font = context.batcher.getFont();
        boolean expression = expressionSupport.isActive();
        String label = this.trackpad.forcedLabel == null ? UITrackpad.format(this.trackpad.getValue()) : this.trackpad.forcedLabel.get();

        if (expression)
        {
            label = font.limitToWidth(expressionSupport.getText(), this.trackpad.area.w - EXPRESSION_PADDING * 2);
        }

        int lx = this.trackpad.area.mx(font.getWidth(label));
        int ly = this.trackpad.area.my() - font.getHeight() / 2;
        SyntaxLine highlighted = expressionSupport.getHighlighted();

        if (expression && highlighted != null && !expressionSupport.hasIssue())
        {
            /* Centred like the plain text while it fits; from the left edge and cut once it does not */
            String text = expressionSupport.getText();
            int maxX = this.trackpad.area.ex() - EXPRESSION_PADDING;
            int width = highlighted.getWidth(font, text);
            int hx = Math.max(this.trackpad.area.x + EXPRESSION_PADDING, this.trackpad.area.mx(width));

            highlighted.render(context, text, hx, ly, maxX);
        }
        else
        {
            context.batcher.text(label, lx, ly, expression ? (expressionSupport.hasIssue() ? Colors.RED : EXPRESSION_COLOR) : this.trackpad.textbox.getColor());
        }

        if (BBSSettings.enableTrackpadIncrements.get() && hover)
        {
            boolean plus = !dragging && plusOne.isInside(context);
            boolean minus = !dragging && minusOne.isInside(context);

            plusOne.render(context.batcher, plus ? 0x22ffffff : 0x0affffff, padding);
            minusOne.render(context.batcher, minus ? 0x22ffffff : 0x0affffff, padding);

            int cy = y + (h - CHEVRON_H) / 2;

            this.renderChevron(context, minusOne.x + (minusOne.w - CHEVRON_W) / 2, cy, false, minus ? Colors.WHITE : Colors.setA(Colors.WHITE, 0.5F));
            this.renderChevron(context, plusOne.x + (plusOne.w - CHEVRON_W) / 2, cy, true, plus ? Colors.WHITE : Colors.setA(Colors.WHITE, 0.5F));
        }
    }

    private void renderChevron(UIContext context, int x, int y, boolean right, int color)
    {
        for (int i = 0; i < CHEVRON_H; i++)
        {
            int dx = Math.abs(i - CHEVRON_H / 2);
            int px = x + (right ? CHEVRON_W - 1 - dx : dx);

            context.batcher.box(px, y + i, px + 1, y + i + 1, color);
        }
    }

    private int getTrackX()
    {
        return this.trackpad.area.x + SLIDER_VALUE_W + SLIDER_GAP;
    }

    private int getTrackW()
    {
        return this.trackpad.area.ex() - this.getTrackX();
    }

    private int getKnobSize()
    {
        return this.trackpad.area.h - SLIDER_INSET * 2;
    }
}
