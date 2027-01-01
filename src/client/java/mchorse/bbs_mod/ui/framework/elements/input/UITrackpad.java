package mchorse.bbs_mod.ui.framework.elements.input;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Cursors;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.math.MathBuilder;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragEndEvent;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragStartEvent;
import mchorse.bbs_mod.ui.framework.elements.input.text.UIBaseTextbox;
import mchorse.bbs_mod.ui.framework.elements.input.text.highlighting.ISyntaxHighlighter;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.Factor;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public class UITrackpad extends UIBaseTextbox
{
    private static final double SLIDER_MAX_RANGE = 1000D;

    private static final Set<Character> allowedNumberCharacters = ".-+/*^%() ".chars()
        .mapToObj((o) -> (char) o)
        .collect(Collectors.toSet());
    private static final Factor globalFactor = new Factor(20, 1, 40, (x) ->
    {
        if (x <= 10) return x / 100D;
        else if (x <= 20) return (x - 10) / 10D;
        else if (x <= 30) return (x - 20) / 1D;

        return (x - 30) * 10D;
    });

    private static final DecimalFormat FORMAT;
    /** For what the other one would show as 0, or with a single digit. */
    private static final DecimalFormat SMALL;
    private static final double SMALL_BELOW = 0.01D;
    /** A drag of the bar of a slider while Alt is held goes over this part of its range in each pixel. */
    private static final double FINE_SLIDER = 0.0005D;

    public Consumer<Double> callback;

    protected double value;

    /* Trackpad options */
    public double strong = 1D;
    public double normal = 0.25D;
    public double weak = 0.05D;
    public double increment = 1D;
    public double sliderStep;
    public double min = Float.NEGATIVE_INFINITY;
    public double max = Float.POSITIVE_INFINITY;
    public boolean integer;
    public boolean delayedInput;
    public boolean onlyNumbers;
    /** Whether it stays a trackpad when its range is short enough for a slider. */
    private boolean withoutSlider;

    public boolean relative;
    public boolean allowCanceling = true;
    public IKey forcedLabel;

    private final TrackpadExpressionSupport expressionSupport = new TrackpadExpressionSupport(this);
    private final TrackpadSliderRenderer sliderRenderer = new TrackpadSliderRenderer(this);
    private final TrackpadDragController dragController = new TrackpadDragController(this);

    private boolean laidOutSlider;

    /* Value dragging fields */
    private boolean wasInside;
    private boolean dragging;
    private int initialX;
    private int initialY;
    private double lastValue;

    private long time;
    private Area plusOne = new Area();
    private Area minusOne = new Area();

    static
    {
        FORMAT = createFormat("#.###");
        SMALL = createFormat("#.######");
    }

    private static DecimalFormat createFormat(String pattern)
    {
        DecimalFormat format = new DecimalFormat(pattern, new DecimalFormatSymbols(Locale.ENGLISH));

        format.setRoundingMode(RoundingMode.HALF_EVEN);
        format.setGroupingUsed(false);

        return format;
    }

    public static void updateAmplifier(UIContext context)
    {
        globalFactor.addX((int) context.mouseWheel);
        context.notifyOrUpdate(UIKeys.TRACKPAD_GLOBAL_AMPLIFIER.format(globalFactor.getValue()), Colors.BLUE);
    }

    public static String format(double number)
    {
        return (Math.abs(number) < SMALL_BELOW ? SMALL : FORMAT).format(number).replace(',', '.');
    }

    public UITrackpad()
    {
        this(null);
    }

    public UITrackpad(Consumer<Double> callback)
    {
        super();

        this.callback = callback;

        this.setValue(0);
        this.h(UIConstants.CONTROL_HEIGHT);
    }

    public UITrackpad max(double max)
    {
        this.max = max;

        return this;
    }

    public UITrackpad limit(double min)
    {
        this.min = min;

        return this;
    }

    public UITrackpad limit(double min, double max)
    {
        this.min = min;
        this.max = max;

        return this;
    }

    public UITrackpad limit(ValueInt value)
    {
        return this.limit(value.getMin(), value.getMax(), true);
    }

    public UITrackpad limit(ValueFloat value)
    {
        return this.limit(value.getMin(), value.getMax(), false);
    }

    public UITrackpad limit(ValueDouble value)
    {
        return this.limit(value.getMin(), value.getMax(), false);
    }

    public UITrackpad limit(double min, double max, boolean integer)
    {
        this.integer = integer;

        return this.limit(min, max);
    }

    public boolean isSlider()
    {
        double range = this.max - this.min;

        return !this.withoutSlider && Double.isFinite(range) && range > 0 && range <= SLIDER_MAX_RANGE && !this.expressionSupport.isActive();
    }

    /** Keeps it a trackpad, for a value that would jump too far with a slider over its whole range. */
    public UITrackpad withoutSlider()
    {
        this.withoutSlider = true;

        return this;
    }

    public UITrackpad integer()
    {
        this.integer = true;

        return this;
    }

    public UITrackpad increment(double increment)
    {
        this.increment = increment;

        return this;
    }

    /** Snaps slider drags to multiples of {@code step} while still allowing free manual typing. */
    public UITrackpad sliderStep(double step)
    {
        this.sliderStep = step;

        return this;
    }

    public UITrackpad values(double normal)
    {
        this.normal = normal;
        this.weak = normal / 5F;
        this.strong = normal * 5F;

        return this;
    }

    public UITrackpad values(double normal, double weak, double strong)
    {
        this.normal = normal;
        this.weak = weak;
        this.strong = strong;

        return this;
    }

    public UITrackpad delayedInput()
    {
        this.delayedInput = true;

        return this;
    }

    public UITrackpad onlyNumbers()
    {
        this.onlyNumbers = true;

        return this;
    }

    public UITrackpad relative(boolean relative)
    {
        this.relative = relative;

        return this;
    }

    public UITrackpad forcedLabel(IKey label)
    {
        this.forcedLabel = label;

        return this;
    }

    public UITrackpad disableCanceling()
    {
        this.allowCanceling = false;

        return this;
    }

    public UITrackpad expression(Supplier<String> getter, Consumer<String> setter)
    {
        this.expressionSupport.configure(getter, setter);

        return this;
    }

    public UITrackpad expressionBypass(BooleanSupplier bypass)
    {
        this.expressionSupport.setBypass(bypass);

        return this;
    }

    /**
     * Draws the bound expression in the colours of a highlighter while it is shown in place (opt-in: without one it
     * keeps its single colour). An expression with an issue stays red.
     */
    public UITrackpad expressionHighlighter(ISyntaxHighlighter highlighter)
    {
        this.expressionSupport.setHighlighter(highlighter);

        return this;
    }

    public UITrackpad expressionIssue(BooleanSupplier issue)
    {
        this.expressionSupport.setIssue(issue);

        return this;
    }

    /* Values presets */

    public UITrackpad degrees()
    {
        return this.increment(15D).values(1D, 0.1D, 5D);
    }

    public UITrackpad block()
    {
        return this.increment(1 / 16D).values(1 / 32D, 1 / 128D, 1 / 2D);
    }

    public UITrackpad metric()
    {
        return this.values(0.1D, 0.01D, 1);
    }

    public boolean isDragging()
    {
        return this.dragging;
    }

    public boolean isDraggingTime()
    {
        return this.isDragging() && System.currentTimeMillis() - this.time > 150;
    }

    public double getValue()
    {
        return this.value;
    }

    public void setValue(double value)
    {
        if (this.expressionSupport.isActive())
        {
            this.expressionSupport.syncValue();

            return;
        }

        double previous = this.value;

        this.setValueInternal(value);

        if (this.isFocused() && format(previous).equals(format(this.value)))
        {
            return;
        }

        this.updateTextField();
    }

    void setExpressionValue(double value)
    {
        this.value = this.integer ? (int) value : value;
    }

    void updateTextField()
    {
        if (this.expressionSupport.isActive())
        {
            this.textbox.setText(this.expressionSupport.getText());
        }
        else if (Window.isAltPressed())
        {
            this.textbox.setText(this.integer ? String.valueOf((int) this.value) : String.valueOf(this.value));
        }
        else
        {
            this.textbox.setText(this.integer ? format((int) this.value) : format(this.value));
        }
    }

    void setValueInternal(double value)
    {
        value = MathUtils.clamp(value, this.min, this.max);

        if (this.integer)
        {
            value = (int) value;
        }

        if (value != this.value && this.isSlider())
        {
            this.sliderRenderer.startGlide(this.value);
        }

        this.value = value;
    }

    /** A drag is followed while the elements are drawn, and who is told of the value can add or remove some of them: it is told once they are. */
    void dragTo(UIContext context, double value)
    {
        context.render.postRunnable(() -> this.setValueAndNotify(value));
    }

    public void setValueAndNotify(double value)
    {
        if (this.expressionSupport.isActive() && !this.expressionSupport.isBypassed())
        {
            this.expressionSupport.rewriteLiteral(value);

            return;
        }

        double oldValue = this.value;

        this.setValue(value);
        this.accept(value, oldValue);
    }

    private void accept(double value, double oldValue)
    {
        if (this.callback != null)
        {
            this.callback.accept(this.relative ? value - oldValue : this.value);
        }
    }

    @Override
    public void focus(UIContext context)
    {
        super.focus(context);

        this.updateTextField();
        this.expressionSupport.captureFocusedText(this.textbox.getText());
        this.textbox.setFocused(true);
        this.textbox.moveCursorToEnd();
    }

    @Override
    public void unfocus(UIContext context)
    {
        boolean typing = this.expressionSupport.isEnabled();
        boolean edited = this.expressionSupport.wasEdited(this.textbox.getText());

        if (typing && !edited)
        {
            /* Nothing to commit */
        }
        else if (!typing || !this.expressionSupport.commit())
        {
            this.evaluate();
        }

        super.unfocus(context);

        this.textbox.setFocused(false);

        if (this.expressionSupport.isActive())
        {
            this.expressionSupport.syncValue();

            return;
        }

        if (this.delayedInput || (typing && edited))
        {
            this.setValueAndNotify(this.value);
        }
        else
        {
            this.setValue(this.value);
        }
    }

    @Override
    public void resize()
    {
        super.resize();

        int w = this.area.w < 60 ? 10 : 14;

        this.layoutTextbox();

        this.plusOne.copy(this.area);
        this.minusOne.copy(this.area);
        this.plusOne.w = this.minusOne.w = w;
        this.plusOne.x = this.area.ex() - w;
    }

    private void layoutTextbox()
    {
        boolean slider = this.isSlider();

        this.laidOutSlider = slider;
        this.textbox.area.copy(this.area);

        if (slider)
        {
            this.textbox.area.w = TrackpadSliderRenderer.SLIDER_VALUE_W;
        }
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.allowCanceling && context.mouseButton == 1 && this.isDragging())
        {
            this.setValueAndNotify(this.lastValue);

            this.wasInside = false;
            this.dragging = false;
            this.dragController.resetShift();

            return true;
        }

        if (context.mouseButton == 2 && this.area.isInside(context))
        {
            this.setValueAndNotify(-this.value);

            return true;
        }

        this.wasInside = this.area.isInside(context);

        if (context.mouseButton == 0)
        {
            if (this.textbox.isFocused())
            {
                this.textbox.mouseClicked(context.mouseX, context.mouseY, context.mouseButton);

                if (!this.textbox.isFocused())
                {
                    context.focus(null);
                }
            }

            if (this.wasInside && !this.textbox.isFocused())
            {
                if (Window.isCtrlPressed())
                {
                    this.setValueAndNotify(Math.round(this.value));
                    this.wasInside = false;

                    return true;
                }

                if (this.isSlider() && !this.sliderRenderer.isOverSliderValue(context))
                {
                    this.sliderRenderer.startDrag();
                    this.sliderRenderer.applySliderValue(context);
                }

                this.dragging = true;
                this.initialX = context.mouseX;
                this.initialY = context.mouseY;
                this.lastValue = this.value;
                this.time = System.currentTimeMillis();

                this.getEvents().emit(new UITrackpadDragStartEvent(this));
            }
        }

        return context.mouseButton == 0 && this.wasInside;
    }

    @Override
    public boolean subMouseReleased(UIContext context)
    {
        if (context.mouseButton == 1 && this.isDragging())
        {
            this.setValueAndNotify(this.lastValue);

            this.wasInside = false;
            this.dragging = false;
            this.dragController.resetShift();

            return true;
        }

        this.textbox.mouseReleased(context.mouseX, context.mouseY, context.mouseButton);

        if (context.mouseButton == 0 && !this.isDraggingTime() && !this.textbox.isFocused())
        {
            if (this.wasInside)
            {
                boolean increments = !this.isSlider() && BBSSettings.enableTrackpadIncrements.get();
                boolean track = this.isSlider() && !this.sliderRenderer.isOverSliderValue(context);

                if (increments && this.plusOne.isInside(context))
                {
                    this.setValueAndNotify(this.value + this.increment);
                }
                else if (increments && this.minusOne.isInside(context))
                {
                    this.setValueAndNotify(this.value - this.increment);
                }
                else if (!track)
                {
                    context.focus(this);
                }
            }
        }

        if (this.delayedInput && this.isDraggingTime())
        {
            this.setValueAndNotify(this.value);
        }

        if (this.dragging)
        {
            this.getEvents().emit(new UITrackpadDragEndEvent(this));
        }

        this.wasInside = false;
        this.dragging = false;
        this.dragController.resetShift();

        return super.subMouseReleased(context);
    }

    @Override
    protected boolean subMouseScrolled(UIContext context)
    {
        Area area = new Area();
        int w = this.area.w / 2;

        area.copy(this.area);
        area.x = area.mx() - w / 2;
        area.w = w;

        if (this.dragging)
        {
            updateAmplifier(context);

            return true;
        }
        else if (area.isInside(context) && context.hasNotScrolledForMore(500) && BBSSettings.enableTrackpadScrolling.get())
        {
            if (context.mouseWheel > 0)
            {
                this.setValueAndNotify(this.value + this.getValueModifier());
            }
            else
            {
                this.setValueAndNotify(this.value - this.getValueModifier());
            }

            return true;
        }

        return super.subMouseScrolled(context);
    }

    @Override
    public boolean subKeyPressed(UIContext context)
    {
        if (this.isFocused())
        {
            if (context.isHeld(InputCodes.KEY_UP))
            {
                this.setValueAndNotify(this.value + this.getValueModifier());

                return true;
            }
            else if (context.isHeld(InputCodes.KEY_DOWN))
            {
                this.setValueAndNotify(this.value - this.getValueModifier());

                return true;
            }
            else if (context.isPressed(InputCodes.KEY_TAB))
            {
                context.focus(this, Window.isShiftPressed() ? -1 : 1);

                return true;
            }
            else if (context.isPressed(InputCodes.KEY_ESCAPE))
            {
                context.unfocus();

                return true;
            }
            else if (context.isPressed(InputCodes.KEY_ENTER))
            {
                context.focus(null);
            }
        }
        else if (this.area.isInside(context))
        {
            if (!context.isFocused() && (context.isPressed(InputCodes.KEY_MINUS) || context.isPressed(InputCodes.KEY_KP_SUBTRACT)))
            {
                this.setValueAndNotify(-this.value);

                return true;
            }
        }

        String old = this.textbox.getText();
        boolean result = this.textbox.keyPressed(context);

        this.syncLiveNumericDraft(old);

        return result;
    }

    @Override
    public boolean subTextInput(UIContext context)
    {
        char inputCharacter = context.getInputCharacter();

        if (this.onlyNumbers && this.isFocused() && !this.numberCharacterAllowed(inputCharacter))
        {
            context.unfocus();

            return false;
        }

        String old = this.textbox.getText();
        boolean result = this.textbox.textInput(inputCharacter);

        this.syncLiveNumericDraft(old);

        return result;
    }

    private void syncLiveNumericDraft(String old)
    {
        String text = this.textbox.getText();

        if (this.textbox.isFocused() && !text.equals(old) && !this.expressionSupport.isEnabled())
        {
            try
            {
                double oldValue = this.value;

                this.setValueInternal(text.isEmpty() ? 0 : Double.parseDouble(text));

                if (!this.delayedInput)
                {
                    this.accept(this.value, oldValue);
                }
            }
            catch (Exception e)
            {}
        }
    }

    private void evaluate()
    {
        String text = this.textbox.getText().trim();

        try
        {
            Float.parseFloat(text);

            return;
        }
        catch (Exception e)
        {}

        try
        {
            MathBuilder builder = new MathBuilder();

            this.setValueAndNotify(builder.parse(text).get().doubleValue());
            this.textbox.moveCursorToEnd();
        }
        catch (Exception e)
        {}
    }

    private boolean numberCharacterAllowed(char character)
    {
        if (this.expressionSupport.isEnabled() && (Character.isLetter(character) || character == '_' || character == ','))
        {
            return true;
        }

        return Character.isDigit(character) || allowedNumberCharacters.contains(character);
    }

    @Override
    public void render(UIContext context)
    {
        int x = this.area.x;
        int y = this.area.y;
        int w = this.area.w;
        int h = this.area.h;

        boolean dragging = this.isDraggingTime();
        boolean hover = this.area.isInside(context);

        if (this.isSlider() != this.laidOutSlider)
        {
            this.layoutTextbox();
        }

        if ((hover || dragging) && !this.textbox.isFocused())
        {
            context.setCursor(Cursors.Cursor.RESIZE_EW);
        }

        if (this.isSlider())
        {
            this.sliderRenderer.renderSlider(context, x, y, w, h);
        }
        else if (this.textbox.isFocused())
        {
            this.textbox.render(context);
        }
        else
        {
            this.sliderRenderer.renderTrackpadBody(
                context, x, y, w, h, dragging, hover, this.initialX, this.plusOne, this.minusOne, this.expressionSupport
            );
        }

        if (dragging && this.isSlider())
        {
            if (this.isFocused())
            {
                context.unfocus();
            }

            this.sliderRenderer.applySliderValue(context);
        }
        else if (dragging)
        {
            this.dragController.updateRelativeDrag(context, this.initialX, this.initialY, this.lastValue, this.expressionSupport.isActive());
        }

        this.renderLockedArea(context);

        super.render(context);
    }

    /** How much a pixel of a drag of the bar of the slider is worth while Alt is held. */
    double getFineSliderStep()
    {
        return Math.min(this.weak, (this.max - this.min) * FINE_SLIDER) * globalFactor.getValue();
    }

    public double getValueModifier()
    {
        double value = this.normal;

        if (Window.isShiftPressed())
        {
            value = this.strong;
        }
        else if (Window.isAltPressed())
        {
            value = this.weak;
        }
        else if (Window.isCtrlPressed())
        {
            value = this.increment;
        }

        return value * globalFactor.getValue();
    }
}
