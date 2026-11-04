package mchorse.bbs_mod.ui.framework.elements.input;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Cursors;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.math.MathBuilder;
import mchorse.bbs_mod.modifiers.math.FieldExpressionLiterals;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragEndEvent;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragStartEvent;
import mchorse.bbs_mod.ui.framework.elements.input.text.UIBaseTextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.animation.Easing;
import mchorse.bbs_mod.ui.utils.animation.UIAnimations;
import mchorse.bbs_mod.utils.Factor;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.Timer;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.client.MinecraftClient;

import org.lwjgl.glfw.GLFW;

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
    private static final int CHEVRON_W = 4;
    private static final int CHEVRON_H = 7;

    private static final int SLIDER_INSET = 3;
    private static final int SLIDER_SHADOW_OFFSET = 1;
    private static final int SLIDER_VALUE_W = 36;
    private static final int SLIDER_VALUE_PADDING = 3;
    /** A step below SURFACE_DARKEST, so the value reads as recessed into the slider */
    private static final int SLIDER_VALUE_BG = Colors.A100 | 0x0a0a0e;
    private static final int SLIDER_GAP = 5;
    private static final int SLIDER_TRACK_H = 3;
    private static final long SLIDER_GLIDE_MS = 140L;
    private static final int EXPRESSION_PADDING = 4;
    /** A fixed light blue for an expression that reads well: the accent color of a theme may be a red, which is the color of a problem */
    private static final int EXPRESSION_COLOR = 0xff7fd8ff;
    /** Same gray an off toggle uses for its track */
    private static final int SLIDER_TRACK_EMPTY = 0x444444;

    /**
     * Bounded fields wider than this stay trackpads. Fields like layer, tick and
     * duration are clamped to Integer.MAX_VALUE, which is technically finite, but
     * mapping pixels onto a range that size makes every drag a catastrophic jump.
     */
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

    public Consumer<Double> callback;

    protected double value;

    /* Trackpad options */
    public double strong = 1D;
    public double normal = 0.25D;
    public double weak = 0.05D;
    public double increment = 1D;
    public double min = Float.NEGATIVE_INFINITY;
    public double max = Float.POSITIVE_INFINITY;
    public boolean integer;
    public boolean delayedInput;
    public boolean onlyNumbers;

    public boolean relative;
    public boolean allowCanceling = true;
    public IKey forcedLabel;

    /* Field expressions (opt-in): the getter gives null when the host cannot have them and an empty text when it has none */
    private Supplier<String> expressionGetter;
    private Consumer<String> expressionSetter;
    /** Whether the expression names something that does not exist; it is drawn in red. */
    private BooleanSupplier expressionIssue = () -> false;
    /** When true, an edit writes a number through the callback even if the field holds an expression (a uniform scale). */
    private BooleanSupplier expressionBypass = () -> false;
    /** The text of the field when it took focus, so only what the user edited is committed. */
    private String focusedText = "";
    private boolean laidOutSlider;

    /* Value dragging fields */
    private boolean wasInside;
    private boolean dragging;
    private int shiftX;
    private int initialX;
    private int initialY;
    private double lastValue;

    private Timer changed = new Timer(30);

    /* Slider knob glide, used for jumps and for smoothing a drag. */
    private double glideFrom;
    private long glideAt;

    private long time;
    private Area plusOne = new Area();
    private Area minusOne = new Area();

    static
    {
        FORMAT = new DecimalFormat("#.###");
        FORMAT.setRoundingMode(RoundingMode.HALF_EVEN);
        FORMAT.setGroupingUsed(false);
        FORMAT.setDecimalFormatSymbols(new DecimalFormatSymbols(Locale.ENGLISH));
    }

    public static void updateAmplifier(UIContext context)
    {
        globalFactor.addX((int) context.mouseWheel);
        context.notifyOrUpdate(UIKeys.TRACKPAD_GLOBAL_AMPLIFIER.format(globalFactor.getValue()), Colors.BLUE);
    }

    public static String format(double number)
    {
        return FORMAT.format(number).replace(',', '.');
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

    /**
     * A trackpad with a bounded range renders and drags as a slider. Trackpads with
     * an open end keep the classic relative dragging.
     */
    public boolean isSlider()
    {
        double range = this.max - this.min;

        return Double.isFinite(range) && range > 0 && range <= SLIDER_MAX_RANGE && !this.expressionActive();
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

    /**
     * Lets the field hold an expression with names (such as {@code 16 + bbs.global.strength}) instead of a number. While it has
     * one the field shows its text, and dragging, the wheel, the chevrons and the arrow keys change its last numeric literal.
     *
     * @param getter gives the expression ("" when none) or {@code null} when the host cannot have expressions at all
     * @param setter stores the expression; an empty text removes it
     */
    public UITrackpad expression(Supplier<String> getter, Consumer<String> setter)
    {
        this.expressionGetter = getter;
        this.expressionSetter = setter;

        return this;
    }

    public UITrackpad expressionBypass(BooleanSupplier bypass)
    {
        this.expressionBypass = bypass;

        return this;
    }

    public UITrackpad expressionIssue(BooleanSupplier issue)
    {
        this.expressionIssue = issue;

        return this;
    }

    private boolean expressionEnabled()
    {
        return this.expressionGetter != null && this.expressionGetter.get() != null;
    }

    private boolean expressionActive()
    {
        if (this.expressionGetter == null)
        {
            return false;
        }

        String text = this.expressionGetter.get();

        return text != null && !text.isEmpty();
    }

    /** The field shows the last literal of its expression as its value, so a drag continues from it. */
    private void syncExpressionValue()
    {
        this.setExpressionValue(FieldExpressionLiterals.offset(this.expressionGetter.get()));

        if (!this.isFocused())
        {
            this.updateTextField();
        }
    }

    /**
     * The value an expression is dragged at is a term of its text, not the value of the field, so the range of the field does not
     * apply to it (a 16 in a field that goes from 0 to 10 stays 16).
     */
    private void setExpressionValue(double value)
    {
        this.value = this.integer ? (int) value : value;
    }

    /**
     * Changes what a drag edits in the expression to a value, keeping the rest of the text: the last literal, or a {@code + n} /
     * {@code - n} added at the end when the text has none.
     */
    private void rewriteLiteral(double value)
    {
        String text = this.expressionGetter.get();
        String draft = this.textbox.getText().trim();

        /* A draft being typed is the base, so an arrow key does not throw it away */
        if (this.isFocused() && FieldExpressionLiterals.hasName(draft))
        {
            text = draft;
        }

        this.setExpressionValue(value);
        this.expressionSetter.accept(FieldExpressionLiterals.set(text, this.value));
        this.updateTextField();
    }

    /**
     * Commits the text the user edited. A text with a name is an expression and is stored; a plain number replaces the expression
     * as a number; arithmetic without names is left to {@link #evaluate()}.
     *
     * @return whether the text was handled here
     */
    private boolean commitExpression()
    {
        String text = this.textbox.getText().trim();
        boolean active = this.expressionActive();

        if (text.isEmpty())
        {
            /* An emptied field keeps its expression; with none, it is a 0 */
            if (!active)
            {
                this.setValueInternal(0D);
            }

            return true;
        }

        if (FieldExpressionLiterals.isPlainNumber(text))
        {
            this.expressionSetter.accept("");
            this.setValueInternal(Double.parseDouble(text));

            return true;
        }

        if (FieldExpressionLiterals.hasName(text))
        {
            this.expressionSetter.accept(text);

            return true;
        }

        if (active)
        {
            this.expressionSetter.accept("");
        }

        return false;
    }

    /* Values presets */

    public UITrackpad degrees()
    {
        return this.increment(15D).values(1D, 0.1D, 5D  );
    }

    public UITrackpad block()
    {
        return this.increment(1 / 16D).values(1 / 32D, 1 / 128D, 1 / 2D);
    }

    public UITrackpad metric()
    {
        return this.values(0.1D, 0.01D, 1);
    }

    /**
     * Whether this trackpad is dragging
     */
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

    /**
     * Set the value of the field. The input value would be rounded up to 3
     * decimal places.
     */
    public void setValue(double value)
    {
        /* A field with an expression shows the literal it drags, not the evaluated value a model refresh brings */
        if (this.expressionActive())
        {
            this.syncExpressionValue();

            return;
        }

        double previous = this.value;

        this.setValueInternal(value);

        /* Model refreshes must not replace a focused numeric draft, including float round trips. */
        if (this.isFocused() && format(previous).equals(format(this.value)))
        {
            return;
        }

        this.updateTextField();
    }

    private void updateTextField()
    {
        if (this.expressionActive())
        {
            this.textbox.setText(this.expressionGetter.get());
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

    private void setValueInternal(double value)
    {
        value = MathUtils.clamp(value, this.min, this.max);

        if (this.integer)
        {
            value = (int) value;
        }

        /* Start the glide from where the knob currently *looks* like it is, not from the
         * old value. Restarting from the drawn position every frame turns a drag into a
         * smooth follow, while a one off jump still eases across in one go. */
        if (value != this.value && this.isSlider())
        {
            this.glideFrom = this.getGlidedValue();
            this.glideAt = System.currentTimeMillis();
        }

        this.value = value;
    }

    /** Value the slider draws at, which trails the real one just after a jump. */
    private double getGlidedValue()
    {
        if (!UIAnimations.isEnabled() || this.glideAt == 0L)
        {
            this.glideAt = 0L;
            return this.value;
        }

        float t = (System.currentTimeMillis() - this.glideAt) / (float) SLIDER_GLIDE_MS;

        if (t >= 1F)
        {
            this.glideAt = 0L;

            return this.value;
        }

        return Lerps.lerp(this.glideFrom, this.value, Easing.EASE_OUT_CUBIC.ease(t));
    }

    /**
     * Set value of this field and also notify the trackpad listener so it
     * could detect the value change.
     */
    public void setValueAndNotify(double value)
    {
        if (this.expressionActive() && !this.expressionBypass.getAsBoolean())
        {
            this.rewriteLiteral(value);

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
        this.focusedText = this.textbox.getText();
        this.textbox.setFocused(true);
        this.textbox.moveCursorToEnd();
    }

    @Override
    public void unfocus(UIContext context)
    {
        /* With expressions the typing is committed once, here, and only when the user changed the text */
        boolean typing = this.expressionEnabled();
        boolean edited = !typing || !this.textbox.getText().equals(this.focusedText);

        if (typing && !edited)
        {
            /* Nothing to commit */
        }
        else if (!typing || !this.commitExpression())
        {
            this.evaluate();
        }

        super.unfocus(context);

        this.textbox.setFocused(false);

        if (this.expressionActive())
        {
            this.syncExpressionValue();

            return;
        }

        /* Reset the value in case it's out of range */
        if (this.delayedInput || (typing && edited))
        {
            this.setValueAndNotify(this.value);
        }
        else
        {
            this.setValue(this.value);
        }
    }

    /**
     * Update the bounding box of this GUI field
     */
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

    /** The text box takes the whole field, but for the value box of a slider (a field with an expression is never a slider). */
    private void layoutTextbox()
    {
        boolean slider = this.isSlider();

        this.laidOutSlider = slider;
        this.textbox.area.copy(this.area);

        if (slider)
        {
            this.textbox.area.w = SLIDER_VALUE_W;
        }
    }

    /**
     * Delegates mouse click to text field and initiate value dragging if the
     * cursor inside of trackpad's bounding box.
     */
    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.allowCanceling && context.mouseButton == 1 && this.isDragging())
        {
            this.setValueAndNotify(this.lastValue);

            this.wasInside = false;
            this.dragging = false;
            this.shiftX = 0;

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

                /* Clicking the track jumps the slider there, like any OS slider does */
                if (this.isSlider() && !this.isOverSliderValue(context))
                {
                    this.applySliderValue(context);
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

    /**
     * Reset value dragging
     */
    @Override
    public boolean subMouseReleased(UIContext context)
    {
        if (context.mouseButton == 1 && this.isDragging())
        {
            this.setValueAndNotify(this.lastValue);

            this.wasInside = false;
            this.dragging = false;
            this.shiftX = 0;

            return true;
        }

        this.textbox.mouseReleased(context.mouseX, context.mouseY, context.mouseButton);

        if (context.mouseButton == 0 && !this.isDraggingTime() && !this.textbox.isFocused())
        {
            if (this.wasInside)
            {
                boolean increments = !this.isSlider() && BBSSettings.enableTrackpadIncrements.get();
                /* A click on the track already moved the slider on press, so it must not
                 * also open the text field. Typing stays the value box's job. */
                boolean track = this.isSlider() && !this.isOverSliderValue(context);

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
        this.shiftX = 0;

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
            if (context.isHeld(GLFW.GLFW_KEY_UP))
            {
                this.setValueAndNotify(this.value + this.getValueModifier());

                return true;
            }
            else if (context.isHeld(GLFW.GLFW_KEY_DOWN))
            {
                this.setValueAndNotify(this.value - this.getValueModifier());

                return true;
            }
            else if (context.isPressed(GLFW.GLFW_KEY_TAB))
            {
                context.focus(this, Window.isShiftPressed() ? -1 : 1);

                return true;
            }
            else if (context.isPressed(GLFW.GLFW_KEY_ESCAPE))
            {
                context.unfocus();

                return true;
            }
            else if (context.isPressed(GLFW.GLFW_KEY_ENTER))
            {
                context.focus(null);
            }
        }
        else if (this.area.isInside(context))
        {
            if (!context.isFocused() && (context.isPressed(GLFW.GLFW_KEY_MINUS) || context.isPressed(GLFW.GLFW_KEY_KP_SUBTRACT)))
            {
                this.setValueAndNotify(-this.value);

                return true;
            }
        }

        String old = this.textbox.getText();
        boolean result = this.textbox.keyPressed(context);
        String text = this.textbox.getText();

        if (this.textbox.isFocused() && !text.equals(old) && !this.expressionEnabled())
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

        return result;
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
        String text = this.textbox.getText();

        if (this.textbox.isFocused() && !text.equals(old) && !this.expressionEnabled())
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

        return result;
    }

    private boolean numberCharacterAllowed(char character)
    {
        /* A field that can hold an expression takes the letters of a variable name too */
        if (this.expressionEnabled() && (Character.isLetter(character) || character == '_' || character == ','))
        {
            return true;
        }

        return Character.isDigit(character) || allowedNumberCharacters.contains(character);
    }

    /** True while the cursor is over the value box, the part that is a text field. */
    private boolean isOverSliderValue(UIContext context)
    {
        return context.mouseX < this.area.x + SLIDER_VALUE_W;
    }

    /** Move the slider to wherever along the track the cursor is. */
    private void applySliderValue(UIContext context)
    {
        int knob = this.getKnobSize();
        int span = this.getTrackW() - knob;
        double range = this.max - this.min;
        double factor = span <= 0 ? 0D
            : MathUtils.clamp((context.mouseX - this.getTrackX() - knob / 2) / (double) span, 0D, 1D);
        double newValue = this.min + factor * range;

        /* Match setValueInternal's truncation, otherwise an integer field would
         * re-notify its callback every frame of the drag */
        if (this.integer)
        {
            newValue = (int) newValue;
        }

        if (this.value != newValue)
        {
            if (this.delayedInput)
            {
                this.setValue(newValue);
            }
            else
            {
                this.setValueAndNotify(newValue);
            }
        }
    }

    /** Left edge of the slider's track, just past the value box. */
    private int getTrackX()
    {
        return this.area.x + SLIDER_VALUE_W + SLIDER_GAP;
    }

    private int getTrackW()
    {
        return this.area.ex() - this.getTrackX();
    }

    /** The knob is a square, so its side is however tall the track area leaves it. */
    private int getKnobSize()
    {
        return this.area.h - SLIDER_INSET * 2;
    }

    /**
     * Draw the slider: the value in its own box on the left, then a thin track with a
     * flat white knob riding it, over the same one pixel shadow the toggle knob uses.
     */
    private void renderSlider(UIContext context, int x, int y, int w, int h)
    {
        /* Typing replaces just the value box, the track stays visible beside it */
        if (this.textbox.isFocused())
        {
            this.textbox.render(context);
        }
        else
        {
            FontRenderer font = context.batcher.getFont();
            String label = font.limitToWidth(
                this.forcedLabel == null ? format(this.value) : this.forcedLabel.get(),
                SLIDER_VALUE_W - SLIDER_VALUE_PADDING * 2);

            context.batcher.box(x, y, x + SLIDER_VALUE_W, y + h, SLIDER_VALUE_BG);
            context.batcher.text(label, x + (SLIDER_VALUE_W - font.getWidth(label)) / 2,
                this.area.my() - font.getHeight() / 2, this.textbox.getColor());
        }

        int trackX = this.getTrackX();
        int trackW = this.getTrackW();
        int trackY = this.area.my() - SLIDER_TRACK_H / 2;
        int trackB = trackY + SLIDER_TRACK_H;
        int knob = this.getKnobSize();

        double range = this.max - this.min;
        double factor = range <= 0 ? 0 : MathUtils.clamp((this.getGlidedValue() - this.min) / range, 0D, 1D);
        int knobX = trackX + (int) (factor * (trackW - knob));

        context.batcher.box(trackX + SLIDER_SHADOW_OFFSET, trackY + SLIDER_SHADOW_OFFSET,
            trackX + trackW + SLIDER_SHADOW_OFFSET, trackB + SLIDER_SHADOW_OFFSET, Colors.A50);
        context.batcher.box(trackX, trackY, trackX + trackW, trackB, Colors.A100 | SLIDER_TRACK_EMPTY);

        /* The colored part only runs up to the knob */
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

    /**
     * Draw one increment chevron by hand, so it can stay thinner than anything
     * stamped from the icon atlas.
     */
    private void renderChevron(UIContext context, int x, int y, boolean right, int color)
    {
        for (int i = 0; i < CHEVRON_H; i++)
        {
            int dx = Math.abs(i - CHEVRON_H / 2);
            int px = x + (right ? CHEVRON_W - 1 - dx : dx);

            context.batcher.box(px, y + i, px + 1, y + i + 1, color);
        }
    }

    /**
     * Draw the trackpad
     *
     * This method will not only render the text box, background and title label,
     * but also dragging the numerical value based on the mouse input.
     */
    @Override
    public void render(UIContext context)
    {
        int x = this.area.x;
        int y = this.area.y;
        int w = this.area.w;
        int h = this.area.h;
        int padding = 0;

        boolean dragging = this.isDraggingTime();
        boolean hover = this.area.isInside(context);

        /* An expression turns a slider into a plain field (and back) without waiting for a resize */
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
            this.renderSlider(context, x, y, w, h);
        }
        else if (this.textbox.isFocused())
        {
            this.textbox.render(context);
        }
        else
        {
            this.area.render(context.batcher, BBSSettings.SURFACE_DARK);
            context.batcher.outline(x, y, x + w, y + h, hover ? BBSSettings.primaryColor(Colors.A100) : 0x33ffffff);

            if (dragging)
            {
                /* Draw filling background with primary to secondary gradient */
                int c1 = BBSSettings.primaryColor(Colors.A100);
                int c2 = BBSSettings.secondaryColor(Colors.A100);
                int fx = MathUtils.clamp(context.mouseX, this.area.x + padding, this.area.ex() - padding);
                int minX = Math.min(fx, this.initialX);
                int maxX = Math.max(fx, this.initialX);

                context.batcher.gradientHBox(minX, this.area.y + padding, maxX, this.area.ey() - padding, c1, c2);
            }

            FontRenderer font = context.batcher.getFont();
            boolean expression = this.expressionActive();
            String label = this.forcedLabel == null ? format(this.value) : this.forcedLabel.get();

            if (expression)
            {
                label = font.limitToWidth(this.expressionGetter.get(), this.area.w - EXPRESSION_PADDING * 2);
            }

            int lx = this.area.mx(font.getWidth(label));
            int ly = this.area.my() - font.getHeight() / 2;

            /* An expression reads in its own color, so it is not mistaken for a number; red is only for a name that does not exist */
            context.batcher.text(label, lx, ly, expression ? (this.expressionIssue.getAsBoolean() ? Colors.RED : EXPRESSION_COLOR) : this.textbox.getColor());

            /* The increment arrows only show while the trackpad is hovered */
            if (BBSSettings.enableTrackpadIncrements.get() && hover)
            {
                boolean plus = !dragging && this.plusOne.isInside(context);
                boolean minus = !dragging && this.minusOne.isInside(context);

                this.plusOne.render(context.batcher, plus ? 0x22ffffff : 0x0affffff, padding);
                this.minusOne.render(context.batcher, minus ? 0x22ffffff : 0x0affffff, padding);

                int cy = y + (h - CHEVRON_H) / 2;

                this.renderChevron(context, this.minusOne.x + (this.minusOne.w - CHEVRON_W) / 2, cy, false, minus ? Colors.WHITE : Colors.setA(Colors.WHITE, 0.5F));
                this.renderChevron(context, this.plusOne.x + (this.plusOne.w - CHEVRON_W) / 2, cy, true, plus ? Colors.WHITE : Colors.setA(Colors.WHITE, 0.5F));
            }
        }

        if (dragging && this.isSlider())
        {
            if (this.isFocused())
            {
                context.unfocus();
            }

            this.applySliderValue(context);
        }
        else if (dragging)
        {
            MinecraftClient mc = MinecraftClient.getInstance();
            int ww = mc.getWindow().getWidth();

            double factor = Math.ceil(ww / (double) context.menu.width);
            int mouseX = context.globalX(context.mouseX);

            /* Mouse doesn't change immediately the next frame after Mouse.setCursorPosition(),
             * so this is a hack that stops for double shifting */
            if (this.changed.isTime())
            {
                final int border = 5;
                final int borderPadding = border + 1;
                boolean stop = false;

                if (mouseX <= border)
                {
                    Window.moveCursor(ww - (int) (factor * borderPadding), (int) mc.mouse.getY());

                    this.shiftX -= context.menu.width - borderPadding * 2;
                    this.changed.mark();
                    stop = true;
                }
                else if (mouseX >= context.menu.width - border)
                {
                    Window.moveCursor((int) (factor * borderPadding), (int) mc.mouse.getY());

                    this.shiftX += context.menu.width - borderPadding * 2;
                    this.changed.mark();
                    stop = true;
                }

                if (!stop)
                {
                    if (this.isFocused())
                    {
                        context.unfocus();
                    }

                    int dx = (this.shiftX + context.mouseX) - this.initialX;

                    if (dx != 0)
                    {
                        double value = this.getValueModifier();

                        double diff = (Math.abs(dx) - 3) * value;
                        double newValue = this.lastValue + (dx < 0 ? -diff : diff);

                        newValue = diff < 0 ? this.lastValue : newValue;

                        if (this.value != newValue)
                        {
                            /* An expression has nothing to delay: its literal is rewritten as it drags */
                            if (this.delayedInput && !this.expressionActive())
                            {
                                this.setValue(newValue);
                            }
                            else
                            {
                                this.setValueAndNotify(newValue);
                            }
                        }
                    }
                }
            }

            /* Draw active element */
            context.batcher.outlineCenter(this.initialX, this.initialY, 4, Colors.WHITE);
        }

        this.renderLockedArea(context);

        super.render(context);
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
