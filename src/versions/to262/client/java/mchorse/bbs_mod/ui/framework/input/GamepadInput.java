package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.ui.input.GamepadMotion;
import mchorse.bbs_mod.ui.input.VirtualInputState;

/**
 * What a gamepad shares between all the menus: the device, its cursor and what it holds down.
 */
public final class GamepadInput
{
    private final GamepadDevice device = new GamepadDevice();
    private final GamepadRumble rumble = new GamepadRumble(this.device);
    private final GamepadPointer pointer = new GamepadPointer();
    private final VirtualInputState state = new VirtualInputState();
    private final GamepadActionDispatcher dispatcher = new GamepadActionDispatcher(this.state);
    private final GamepadMotion motion = new GamepadMotion();
    private final GamepadDriver driver = new GamepadDriver(this.motion);

    /** Nothing to show in the gamepads before 26.3. */
    public void tick()
    {}

    public GamepadDevice getDevice()
    {
        return this.device;
    }

    public GamepadPointer getPointer()
    {
        return this.pointer;
    }

    /** Mouse buttons and keys the gamepad holds, which count as held for the whole UI. */
    public VirtualInputState getState()
    {
        return this.state;
    }

    /** Movement of the controlled actor. */
    public GamepadMotion getMotion()
    {
        return this.motion;
    }

    public GamepadRumble getRumble()
    {
        return this.rumble;
    }

    GamepadDriver getDriver()
    {
        return this.driver;
    }

    GamepadActionDispatcher getDispatcher()
    {
        return this.dispatcher;
    }
}
