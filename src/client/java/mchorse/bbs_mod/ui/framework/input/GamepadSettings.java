package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.settings.value.ValueGamepadBinding;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.input.GamepadAction;
import mchorse.bbs_mod.ui.input.GamepadButton;
import mchorse.bbs_mod.ui.input.GamepadInputMath;

import java.util.EnumMap;
import java.util.Map;

/**
 * Registers the Gamepad customization category inside {@code keybinds.json}
 * (Settings -> Keybinds -> Gamepad) with sensitivity controls and all 16 Xbox button bindings.
 */
public final class GamepadSettings
{
    public static final String CATEGORY = "gamepad";

    private static final Map<GamepadButton, ValueGamepadBinding> BUTTONS = new EnumMap<>(GamepadButton.class);

    public static ValueFloat cursorSpeed;
    public static ValueFloat scrollSpeed;
    public static ValueFloat deadzone;
    public static ValueFloat triggerThreshold;

    private GamepadSettings()
    {}

    public static void register(SettingsBuilder builder)
    {
        builder.category(CATEGORY);

        cursorSpeed = builder.getFloat("cursor_speed", GamepadInputMath.CURSOR_SPEED_PX_PER_SEC, 100F, 1500F);
        scrollSpeed = builder.getFloat("scroll_speed", GamepadInputMath.SCROLL_SPEED_PER_SEC, 2F, 40F);
        deadzone = builder.getFloat("deadzone", GamepadInputMath.STICK_DEADZONE, 0.02F, 0.5F);
        triggerThreshold = builder.getFloat("trigger_threshold", 0.35F, 0.1F, 0.95F);

        BUTTONS.clear();

        for (GamepadButton button : GamepadButton.values())
        {
            ValueGamepadBinding binding = new ValueGamepadBinding(button.id, button.defaultAction);

            builder.register(binding);
            BUTTONS.put(button, binding);
        }
    }

    public static GamepadAction getAction(GamepadButton button)
    {
        ValueGamepadBinding value = BUTTONS.get(button);

        return value != null ? value.get() : button.defaultAction;
    }

    public static float getCursorSpeed()
    {
        return cursorSpeed != null ? cursorSpeed.get() : GamepadInputMath.CURSOR_SPEED_PX_PER_SEC;
    }

    public static float getScrollSpeed()
    {
        return scrollSpeed != null ? scrollSpeed.get() : GamepadInputMath.SCROLL_SPEED_PER_SEC;
    }

    public static float getDeadzone()
    {
        return deadzone != null ? deadzone.get() : GamepadInputMath.STICK_DEADZONE;
    }

    public static float getTriggerThreshold()
    {
        return triggerThreshold != null ? triggerThreshold.get() : 0.35F;
    }
}
