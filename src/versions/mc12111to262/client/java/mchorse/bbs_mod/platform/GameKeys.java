package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.ui.utils.keys.InputCodes;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;

import org.lwjgl.glfw.GLFW;

/** The window of the game and its keys. */
public final class GameKeys
{
    private GameKeys()
    {}

    public static long window()
    {
        return window(Minecraft.getInstance().getWindow());
    }

    public static long window(Window window)
    {
        return window.handle();
    }

    public static boolean isDown(int key)
    {
        return InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), key);
    }

    public static boolean isMouseDown(int button)
    {
        return GLFW.glfwGetMouseButton(window(), button) == InputCodes.PRESS;
    }

    /** @return what the keyboard of the user has written on the key, or {@code null} */
    public static String nameOf(int key)
    {
        return GLFW.glfwGetKeyName(key, 0);
    }

    /** @return whether the game holds the cursor, as it does to look around */
    public static boolean isCursorHeld(long window)
    {
        return GLFW.glfwGetInputMode(window, GLFW.GLFW_CURSOR) == GLFW.GLFW_CURSOR_DISABLED;
    }

    public static boolean matches(KeyMapping binding, int key, int scanCode)
    {
        return binding.matches(new KeyEvent(key, scanCode, 0));
    }

    public static InputConstants.Key of(int key, int scanCode)
    {
        return InputConstants.getKey(new KeyEvent(key, scanCode, 0));
    }
}
