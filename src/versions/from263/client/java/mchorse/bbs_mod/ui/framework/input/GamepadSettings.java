package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.settings.value.ValueGamepadBinding;
import mchorse.bbs_mod.settings.value.ValueGamepadDevice;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.ui.input.GamepadAction;
import mchorse.bbs_mod.ui.input.GamepadBinding;
import mchorse.bbs_mod.ui.input.GamepadButton;
import mchorse.bbs_mod.ui.input.GamepadContext;
import mchorse.bbs_mod.ui.input.GamepadInputMath;
import mchorse.bbs_mod.ui.input.GamepadLayout;
import mchorse.bbs_mod.ui.input.GamepadStyle;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Registers the gamepad categories inside {@code keybinds.json}: sensitivity along with the
 * bindings of the interface, and the bindings of every other context.
 */
public final class GamepadSettings
{
    private static final Map<GamepadContext, Map<GamepadButton, ValueGamepadBinding>> BINDINGS = new EnumMap<>(GamepadContext.class);

    private static final List<ValueGamepadBinding> RADIAL = new ArrayList<>();
    private static final String RADIAL_CATEGORY = "gamepad_radial";

    public static ValueFloat cursorSpeed;
    public static ValueFloat scrollSpeed;
    public static ValueFloat deadzone;
    public static ValueFloat triggerThreshold;
    public static ValueFloat lookSpeed;
    public static ValueBoolean invertLook;
    public static ValueBoolean gyro;
    public static ValueFloat gyroSensitivity;
    public static ValueBoolean recordSticks;
    /** Which gamepad to use, see {@link GamepadDevice#getConnected}, empty for the first one there is. */
    public static ValueGamepadDevice device;
    /** Ordinal of a {@link GamepadStyle}. */
    public static ValueInt buttonStyle;
    public static ValueFloat vibration;
    public static ValueBoolean light;
    public static ValueBoolean showHints;
    public static ValueBoolean screenKeyboard;

    private GamepadSettings()
    {}

    public static void register(SettingsBuilder builder)
    {
        for (GamepadContext context : GamepadContext.values())
        {
            builder.category(context.category);

            if (context == GamepadContext.INTERFACE)
            {
                registerSensitivity(builder);
            }
            else if (context == GamepadContext.ACTOR)
            {
                recordSticks = builder.getBoolean("record_sticks", false);
            }

            registerBindings(builder, context);
        }

        builder.category(RADIAL_CATEGORY);

        for (int i = 0; i < GamepadLayout.RADIAL_SLOTS; i++)
        {
            ValueGamepadBinding slot = new ValueGamepadBinding("slot_" + (i + 1), null, GamepadLayout.getRadial(i));

            builder.register(slot);
            RADIAL.add(slot);
        }
    }

    private static void registerSensitivity(SettingsBuilder builder)
    {
        device = new ValueGamepadDevice("device");
        builder.register(device);
        buttonStyle = builder.getInt("button_style", GamepadStyle.AUTO.ordinal(), 0, GamepadStyle.values().length - 1);
        vibration = builder.getFloat("vibration", 0.5F, 0F, 1F);
        light = builder.getBoolean("light", true);
        showHints = builder.getBoolean("show_hints", false);
        screenKeyboard = builder.getBoolean("screen_keyboard", true);
        cursorSpeed = builder.getFloat("cursor_speed", GamepadInputMath.CURSOR_SPEED_PX_PER_SEC, 100F, 1500F);
        scrollSpeed = builder.getFloat("scroll_speed", GamepadInputMath.SCROLL_SPEED_PER_SEC, 2F, 40F);
        deadzone = builder.getFloat("deadzone", GamepadInputMath.STICK_DEADZONE, 0.02F, 0.5F);
        triggerThreshold = builder.getFloat("trigger_threshold", 0.35F, 0.1F, 0.95F);
        lookSpeed = builder.getFloat("look_speed", GamepadInputMath.LOOK_DEGREES_PER_SEC, 20F, 500F);
        invertLook = builder.getBoolean("invert_look", false);
        gyro = builder.getBoolean("gyro", false);
        gyroSensitivity = builder.getFloat("gyro_sensitivity", 1F, 0.1F, 5F);
    }

    private static void registerBindings(SettingsBuilder builder, GamepadContext context)
    {
        Map<GamepadButton, ValueGamepadBinding> bindings = new EnumMap<>(GamepadButton.class);
        GamepadLayout layout = GamepadLayout.getDefault(context);

        for (GamepadButton button : GamepadButton.values())
        {
            ValueGamepadBinding plain = new ValueGamepadBinding(button.id, button, layout.getPlain(button, context));
            ValueGamepadBinding combined = new ValueGamepadBinding("combined_" + button.id, button, layout.getCombined(button));

            combined.invisible();
            plain.setCombined(combined);
            builder.register(plain);
            builder.register(combined);
            bindings.put(button, plain);
        }

        BINDINGS.put(context, bindings);
    }

    /**
     * What a button does right now. A combination that isn't set does the same as the button alone,
     * and a button that isn't set in a context does the same as in the interface.
     */
    public static GamepadBinding getBinding(GamepadContext context, GamepadButton button, boolean modifier)
    {
        GamepadBinding binding = find(context, button, modifier);

        if (binding.is(GamepadAction.INHERIT) && context != GamepadContext.INTERFACE)
        {
            binding = find(GamepadContext.INTERFACE, button, modifier);
        }

        return binding.is(GamepadAction.INHERIT) ? GamepadBinding.NONE : binding;
    }

    private static GamepadBinding find(GamepadContext context, GamepadButton button, boolean modifier)
    {
        ValueGamepadBinding value = BINDINGS.get(context).get(button);

        if (modifier && !value.getCombined().get().is(GamepadAction.INHERIT))
        {
            return value.getCombined().get();
        }

        /* The combination of the interface comes before the plain binding of the context */
        if (modifier && context != GamepadContext.INTERFACE && !BINDINGS.get(GamepadContext.INTERFACE).get(button).getCombined().get().is(GamepadAction.INHERIT))
        {
            return GamepadBinding.INHERIT;
        }

        return value.get();
    }

    public static GamepadBinding getRadialBinding(int slot)
    {
        return RADIAL.get(slot).get();
    }

    /** @return which gamepad to use, or an empty string */
    public static String getDevice()
    {
        return device.get();
    }

    /** @return the style that was picked, which may be {@link GamepadStyle#AUTO} */
    public static GamepadStyle getStyle()
    {
        return GamepadStyle.values()[buttonStyle.get()];
    }

    public static float getVibration()
    {
        return vibration.get();
    }

    /** Whether the light of the gamepad tells when it is recording. */
    public static boolean isUsingLight()
    {
        return light.get();
    }

    /** Whether to always tell what the buttons do, and not only with the modifier held. */
    public static boolean isShowingHints()
    {
        return showHints.get();
    }

    public static boolean hasScreenKeyboard()
    {
        return screenKeyboard.get();
    }

    public static float getCursorSpeed()
    {
        return cursorSpeed.get();
    }

    public static float getScrollSpeed()
    {
        return scrollSpeed.get();
    }

    public static float getDeadzone()
    {
        return deadzone.get();
    }

    public static float getTriggerThreshold()
    {
        return triggerThreshold.get();
    }

    /** Degrees per second with the stick all the way. */
    public static float getLookSpeed()
    {
        return lookSpeed.get();
    }

    public static boolean isLookInverted()
    {
        return invertLook.get();
    }

    /** Whether moving the gamepad itself looks around. */
    public static boolean isUsingGyro()
    {
        return gyro.get();
    }

    /** How much it looks around for what the gamepad turns, 1 is the same. */
    public static float getGyroSensitivity()
    {
        return gyroSensitivity.get();
    }

    /** Whether the sticks and triggers fill their channels while they also walk and turn the actor. */
    public static boolean isRecordingSticks()
    {
        return recordSticks.get();
    }
}
