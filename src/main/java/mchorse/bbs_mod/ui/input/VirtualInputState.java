package mchorse.bbs_mod.ui.input;

import java.util.HashMap;
import java.util.Map;

/**
 * Mouse buttons and keys held by something other than the physical mouse and keyboard.
 *
 * <p>Holds are counted: when two gamepad buttons hold the same mouse button, letting go of
 * one of them doesn't end the drag the other one still holds.</p>
 */
public final class VirtualInputState
{
    private final Map<Integer, Integer> buttons = new HashMap<>();
    private final Map<Integer, Integer> keys = new HashMap<>();

    /** @return whether this is the first hold, the one that has to be sent as a press */
    public boolean pressButton(int button)
    {
        return this.buttons.merge(button, 1, Integer::sum) == 1;
    }

    /** @return whether this was the last hold, the one that has to be sent as a release */
    public boolean releaseButton(int button)
    {
        return this.release(this.buttons, button);
    }

    /** @return whether this is the first hold, the one that has to be sent as a press */
    public boolean pressKey(int key)
    {
        return this.keys.merge(key, 1, Integer::sum) == 1;
    }

    /** @return whether this was the last hold, the one that has to be sent as a release */
    public boolean releaseKey(int key)
    {
        return this.release(this.keys, key);
    }

    public boolean isButtonHeld(int button)
    {
        return this.buttons.containsKey(button);
    }

    public boolean isKeyHeld(int key)
    {
        return this.keys.containsKey(key);
    }

    private boolean release(Map<Integer, Integer> held, int id)
    {
        Integer count = held.get(id);

        if (count == null)
        {
            return false;
        }

        if (count > 1)
        {
            held.put(id, count - 1);

            return false;
        }

        held.remove(id);

        return true;
    }
}
