package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.settings.value.ValueGamepadBinding;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.input.GamepadAction;
import mchorse.bbs_mod.ui.input.GamepadBinding;
import mchorse.bbs_mod.ui.input.GamepadButton;
import mchorse.bbs_mod.ui.input.GamepadContext;
import mchorse.bbs_mod.ui.input.GamepadInputMath;
import mchorse.bbs_mod.ui.input.GamepadLayout;

import java.util.EnumMap;
import java.util.Map;

/**
 * Registers the gamepad categories inside {@code keybinds.json}: sensitivity along with the
 * bindings of the interface, and the bindings of every other context.
 */
public final class GamepadSettings
{
    private static final Map<GamepadContext, Map<GamepadButton, ValueGamepadBinding>> BINDINGS = new EnumMap<>(GamepadContext.class);

    public static ValueFloat cursorSpeed;
    public static ValueFloat scrollSpeed;
    public static ValueFloat deadzone;
    public static ValueFloat triggerThreshold;
    public static ValueFloat lookSpeed;
    public static ValueBoolean invertLook;
    public static ValueBoolean recordSticks;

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
    }

    private static void registerSensitivity(SettingsBuilder builder)
    {
        cursorSpeed = builder.getFloat("cursor_speed", GamepadInputMath.CURSOR_SPEED_PX_PER_SEC, 100F, 1500F);
        scrollSpeed = builder.getFloat("scroll_speed", GamepadInputMath.SCROLL_SPEED_PER_SEC, 2F, 40F);
        deadzone = builder.getFloat("deadzone", GamepadInputMath.STICK_DEADZONE, 0.02F, 0.5F);
        triggerThreshold = builder.getFloat("trigger_threshold", 0.35F, 0.1F, 0.95F);
        lookSpeed = builder.getFloat("look_speed", GamepadInputMath.LOOK_DEGREES_PER_SEC, 20F, 500F);
        invertLook = builder.getBoolean("invert_look", false);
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

    /** Whether the sticks and triggers fill their channels while they also walk and turn the actor. */
    public static boolean isRecordingSticks()
    {
        return recordSticks.get();
    }
}
