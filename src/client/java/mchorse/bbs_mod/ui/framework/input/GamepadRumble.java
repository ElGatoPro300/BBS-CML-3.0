package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.BBSSettings;

/**
 * Short vibrations that confirm what can't be seen well while using the gamepad.
 */
public final class GamepadRumble
{
    private final GamepadDevice device;
    /** Loaded with the first vibration. */
    private XInputMotors motors;
    private long until;
    private int ordinal = -1;

    GamepadRumble(GamepadDevice device)
    {
        this.device = device;
    }

    /** @param strength from 0 to 1, over the one in the settings */
    public void pulse(float strength, long durationMs)
    {
        float value = strength * GamepadSettings.getVibration();
        int ordinal = this.device.getXInputOrdinal();

        if (!BBSSettings.gamepadMode.get() || value <= 0F || ordinal < 0)
        {
            return;
        }

        if (this.motors == null)
        {
            this.motors = new XInputMotors();
        }

        this.stop();
        this.ordinal = ordinal;
        this.until = System.currentTimeMillis() + durationMs;
        this.motors.set(ordinal, value);
    }

    void update(long now)
    {
        if (this.ordinal >= 0 && now >= this.until)
        {
            this.stop();
        }
    }

    void stop()
    {
        if (this.ordinal >= 0)
        {
            this.motors.set(this.ordinal, 0F);
            this.ordinal = -1;
        }
    }
}
