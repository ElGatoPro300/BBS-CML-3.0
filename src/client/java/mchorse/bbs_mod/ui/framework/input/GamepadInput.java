package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.ui.input.VirtualInputState;

/**
 * What a gamepad shares between all the menus: the device, its cursor and what it holds down.
 */
public final class GamepadInput
{
    private final GamepadDevice device = new GamepadDevice();
    private final GamepadPointer pointer = new GamepadPointer();
    private final VirtualInputState state = new VirtualInputState();
    private final GamepadActionDispatcher dispatcher = new GamepadActionDispatcher(this.state);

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

    GamepadActionDispatcher getDispatcher()
    {
        return this.dispatcher;
    }
}
