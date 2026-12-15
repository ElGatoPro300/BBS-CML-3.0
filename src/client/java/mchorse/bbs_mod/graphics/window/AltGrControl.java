package mchorse.bbs_mod.graphics.window;

import mchorse.bbs_mod.ui.utils.keys.InputCodes;

/**
 * The Control key that Windows makes up when AltGr (the right Alt of many layouts) is pressed.
 * GLFW takes it out when both messages are waiting together; when the one of Alt is late, the
 * press of Control gets through and its release does not, and Control stays held for the game
 * until it is pressed for real. Read here from the key events, so that it can be told apart.
 */
public final class AltGrControl
{
    /** The made up Control and its Alt are one press: this is how late the second one may be. */
    private static final long TOGETHER_NANOS = 250_000_000L;

    /** Whether the last key event was the one of the left Control going down, and when. */
    private static boolean controlWentDown;
    private static long controlAt;
    private static boolean fake;

    private AltGrControl()
    {}

    public static void onKey(int key, int action)
    {
        boolean down = action != InputCodes.RELEASE;
        long now = System.nanoTime();

        if (key == InputCodes.KEY_LEFT_CONTROL)
        {
            fake = false;
            controlWentDown = down;
            controlAt = now;

            return;
        }

        if (key == InputCodes.KEY_RIGHT_ALT && down && controlWentDown && now - controlAt < TOGETHER_NANOS)
        {
            fake = true;
        }

        controlWentDown = false;
    }

    /** @return whether the left Control that reads as held is the made up one */
    public static boolean isFake()
    {
        return fake;
    }
}
