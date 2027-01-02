package mchorse.bbs_mod.ui.framework.elements.input.drag;

import mchorse.bbs_mod.ui.utils.keys.InputCodes;

/**
 * Numeric keypad input state machine during transform gestures.
 */
public class TransformNumericInput
{
    public enum Result
    {
        IGNORED,
        CONSUMED,
        CHANGED,
        EMPTIED;
    }

    private final StringBuilder input = new StringBuilder();
    private final StringBuilder divisor = new StringBuilder();
    private boolean negative;
    private boolean active;
    private boolean dividing;

    public boolean isActive()
    {
        return this.active;
    }

    public Result feedKey(int key)
    {
        int digit = digit(key);

        if (digit >= 0)
        {
            this.activeBuffer().append((char) ('0' + digit));
            this.active = true;

            return Result.CHANGED;
        }

        if (key == InputCodes.KEY_PERIOD || key == InputCodes.KEY_KP_DECIMAL)
        {
            StringBuilder buffer = this.activeBuffer();

            if (buffer.indexOf(".") < 0)
            {
                if (buffer.length() == 0)
                {
                    buffer.append('0');
                }

                buffer.append('.');
                this.active = true;

                return Result.CHANGED;
            }

            return Result.CONSUMED;
        }

        if (key == InputCodes.KEY_MINUS || key == InputCodes.KEY_KP_SUBTRACT)
        {
            this.negative = !this.negative;
            this.active = true;

            return Result.CHANGED;
        }

        if (key == InputCodes.KEY_SLASH || key == InputCodes.KEY_KP_DIVIDE)
        {
            if (this.dividing)
            {
                this.divisor.setLength(0);
                this.dividing = false;
            }
            else
            {
                this.dividing = true;
            }

            this.active = true;

            return Result.CHANGED;
        }

        if (key == InputCodes.KEY_BACKSPACE)
        {
            if (!this.active)
            {
                return Result.IGNORED;
            }

            if (this.dividing)
            {
                if (this.divisor.length() > 0)
                {
                    this.divisor.deleteCharAt(this.divisor.length() - 1);
                }
                else
                {
                    this.dividing = false;
                }

                return Result.CHANGED;
            }

            if (this.input.length() > 0)
            {
                this.input.deleteCharAt(this.input.length() - 1);
            }
            else
            {
                this.negative = false;
            }

            return this.input.length() == 0 && !this.negative ? Result.EMPTIED : Result.CHANGED;
        }

        return Result.IGNORED;
    }

    public double value()
    {
        double value = parse(this.input);

        if (this.negative)
        {
            value = -value;
        }

        if (this.dividing)
        {
            double divisor = parse(this.divisor);

            if (divisor != 0D)
            {
                value /= divisor;
            }
        }

        return value;
    }

    public String display()
    {
        String display = (this.negative ? "-" : "") + (this.input.length() > 0 ? this.input.toString() : "0");

        if (this.dividing)
        {
            display += " / " + this.divisor;
        }

        return display;
    }

    public void clear()
    {
        this.input.setLength(0);
        this.divisor.setLength(0);
        this.negative = false;
        this.dividing = false;
        this.active = false;
    }

    private StringBuilder activeBuffer()
    {
        return this.dividing ? this.divisor : this.input;
    }

    private static int digit(int key)
    {
        if (key >= InputCodes.KEY_0 && key <= InputCodes.KEY_9)
        {
            return key - InputCodes.KEY_0;
        }

        if (key >= InputCodes.KEY_KP_0 && key <= InputCodes.KEY_KP_9)
        {
            return key - InputCodes.KEY_KP_0;
        }

        return -1;
    }

    private static double parse(CharSequence buffer)
    {
        if (buffer.length() == 0)
        {
            return 0D;
        }

        try
        {
            return Double.parseDouble(buffer.toString());
        }
        catch (NumberFormatException e)
        {
            return 0D;
        }
    }
}
