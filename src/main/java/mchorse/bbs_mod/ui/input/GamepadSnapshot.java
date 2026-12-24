package mchorse.bbs_mod.ui.input;

/**
 * State of a gamepad at one moment: every button, both sticks and both triggers.
 */
public final class GamepadSnapshot
{
    /** A trigger lets go a bit below the point where it engages, so a shaky finger doesn't fire it twice. */
    private static final float TRIGGER_RELEASE_FACTOR = 0.7F;

    private final boolean[] buttons = new boolean[GamepadButton.values().length];

    public float leftX;
    public float leftY;
    public float rightX;
    public float rightY;
    public float leftTrigger;
    public float rightTrigger;

    public boolean isDown(GamepadButton button)
    {
        return this.buttons[button.ordinal()];
    }

    public void setButton(GamepadButton button, boolean down)
    {
        this.buttons[button.ordinal()] = down;
    }

    /** @param left pressure from 0 to 1, same for {@code right} */
    public void setTriggers(float left, float right, float threshold)
    {
        this.leftTrigger = left;
        this.rightTrigger = right;
        this.setTrigger(GamepadButton.LT, left, threshold);
        this.setTrigger(GamepadButton.RT, right, threshold);
    }

    /** @return whether someone is touching the gamepad */
    public boolean isUsed(float deadzone)
    {
        for (boolean button : this.buttons)
        {
            if (button)
            {
                return true;
            }
        }

        return Math.hypot(this.leftX, this.leftY) > deadzone || Math.hypot(this.rightX, this.rightY) > deadzone;
    }

    public void clear()
    {
        this.leftX = this.leftY = this.rightX = this.rightY = 0F;
        this.leftTrigger = this.rightTrigger = 0F;

        for (int i = 0; i < this.buttons.length; i++)
        {
            this.buttons[i] = false;
        }
    }

    private void setTrigger(GamepadButton button, float value, float threshold)
    {
        float limit = this.isDown(button) ? threshold * TRIGGER_RELEASE_FACTOR : threshold;

        this.setButton(button, value >= limit);
    }
}
