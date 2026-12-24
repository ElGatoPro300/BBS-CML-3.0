package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.BBSSettings;

import com.mojang.logging.LogUtils;

import org.lwjgl.glfw.GLFWNativeWin32;

import org.slf4j.Logger;

import java.util.HashMap;
import java.util.Map;

import com.sun.jna.Platform;

/**
 * Touches of every window of BBS, where the system can tell them from the mouse. That is only
 * Windows; elsewhere the menus make do with the mouse that the system makes out of the first finger.
 */
public final class TouchInput
{
    private static final Logger LOGGER = LogUtils.getLogger();

    /** By the GLFW handle of the window. */
    private final Map<Long, WindowsTouchHook> hooks = new HashMap<>();
    private boolean failed;

    /** @return the touches of a window, or {@code null} when only the mouse is there */
    WindowsTouchHook get(long window)
    {
        if (this.failed || !Platform.isWindows())
        {
            return null;
        }

        WindowsTouchHook hook = this.hooks.get(window);

        if (hook == null || hook.isDestroyed())
        {
            hook = this.install(window);
        }

        return hook;
    }

    private WindowsTouchHook install(long window)
    {
        this.hooks.values().removeIf(WindowsTouchHook::isDestroyed);

        try
        {
            WindowsTouchHook hook = new WindowsTouchHook(GLFWNativeWin32.glfwGetWin32Window(window));

            this.hooks.put(window, hook);

            return hook;
        }
        catch (RuntimeException | LinkageError e)
        {
            LOGGER.warn("Couldn't read the touches from Windows, the touch mode only has one finger", e);
            this.failed = true;

            return null;
        }
    }

    /** Gives the windows back once the touch mode is turned off. */
    public void update()
    {
        if (!this.hooks.isEmpty() && !BBSSettings.touchMode.get())
        {
            this.hooks.values().removeIf(WindowsTouchHook::uninstall);
        }
    }
}
