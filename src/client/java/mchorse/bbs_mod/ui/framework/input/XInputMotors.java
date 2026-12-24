package mchorse.bbs_mod.ui.framework.input;

import com.mojang.logging.LogUtils;

import org.slf4j.Logger;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Platform;
import com.sun.jna.Pointer;
import com.sun.jna.win32.StdCallLibrary;

/**
 * Motors of the gamepads that Windows drives through XInput. GLFW reads gamepads but has no way to
 * make them vibrate.
 */
final class XInputMotors
{
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String[] LIBRARIES = {"xinput1_4", "xinput9_1_0"};
    private static final int MAX_USERS = 4;
    private static final int STATE_SIZE = 16;
    private static final int VIBRATION_SIZE = 4;

    private final XInput library;

    interface XInput extends StdCallLibrary
    {
        int XInputGetState(int user, Pointer state);

        int XInputSetState(int user, Pointer vibration);
    }

    XInputMotors()
    {
        this.library = load();
    }

    private static XInput load()
    {
        if (!Platform.isWindows())
        {
            return null;
        }

        for (String name : LIBRARIES)
        {
            try
            {
                return Native.load(name, XInput.class);
            }
            catch (LinkageError e)
            {
                LOGGER.debug("Couldn't load {} for the vibration of the gamepad", name, e);
            }
        }

        return null;
    }

    /**
     * @param ordinal which one of the connected XInput gamepads
     * @param strength from 0 to 1
     */
    void set(int ordinal, float strength)
    {
        int user = this.library == null || ordinal < 0 ? -1 : this.findUser(ordinal);

        if (user < 0)
        {
            return;
        }

        short speed = (short) Math.round(Math.max(0F, Math.min(1F, strength)) * 0xFFFF);

        try (Memory vibration = new Memory(VIBRATION_SIZE))
        {
            /* The heavy motor is for shocks, a hint is felt better in the light one */
            vibration.setShort(0L, (short) ((speed & 0xFFFF) / 2));
            vibration.setShort(2L, speed);
            this.library.XInputSetState(user, vibration);
        }
    }

    private int findUser(int ordinal)
    {
        try (Memory state = new Memory(STATE_SIZE))
        {
            for (int user = 0; user < MAX_USERS; user++)
            {
                if (this.library.XInputGetState(user, state) == 0 && ordinal-- == 0)
                {
                    return user;
                }
            }
        }

        return -1;
    }
}
