package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.input.GamepadButton;

/**
 * Short vibrations that confirm what can't be seen well while using the gamepad.
 */
public final class GamepadRumble
{
    private static final float TRIGGER_STRENGTH = 0.5F;
    private static final long TRIGGER_MS = 25L;

    private final GamepadDevice device;
    private long until;
    private boolean active;

    GamepadRumble(GamepadDevice device)
    {
        this.device = device;
    }

    /** @param strength from 0 to 1, over the one in the settings */
    public void pulse(float strength, long durationMs)
    {
        float value = strength * GamepadSettings.getVibration();

        if (!BBSSettings.gamepadMode.get() || value <= 0F)
        {
            return;
        }

        this.active = true;
        this.until = System.currentTimeMillis() + durationMs;
        this.device.rumble(value, durationMs);
    }

    /** A light click on the finger when a trigger gets to the point where it counts as pressed. */
    void click(GamepadButton trigger)
    {
        float value = TRIGGER_STRENGTH * GamepadSettings.getVibration();

        if (value > 0F)
        {
            this.device.rumbleTrigger(trigger, value, TRIGGER_MS);
        }
    }

    void update(long now)
    {
        if (this.active && now >= this.until)
        {
            this.stop();
        }
    }

    void stop()
    {
        if (this.active)
        {
            this.active = false;
            this.device.rumble(0F, 0L);
        }
    }
}
