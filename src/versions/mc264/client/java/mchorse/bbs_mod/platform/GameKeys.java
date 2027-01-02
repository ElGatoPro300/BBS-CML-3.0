package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.utils.keys.SdlInput;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;

import com.mojang.blaze3d.platform.InputConstants;

import org.lwjgl.sdl.SDLKeyboard;
import org.lwjgl.sdl.SDLMouse;

/** The window of the game and its keys. The game has the ones of SDL since 26.3; the keys these take are always the ones of BBS, see InputCodes. */
public final class GameKeys
{
    private GameKeys()
    {}

    public static long window()
    {
        return window(Minecraft.getInstance().getWindow());
    }

    public static long window(com.mojang.blaze3d.platform.Window window)
    {
        return window.handle();
    }

    public static boolean isDown(int key)
    {
        return Window.isKeyPressed(key);
    }

    public static boolean isMouseDown(int button)
    {
        return Window.isMouseButtonPressed(button);
    }

    /** @return what the keyboard of the user has written on the key, or {@code null} */
    public static String nameOf(int key)
    {
        int scancode = SdlInput.toScancode(key);
        String name = scancode == 0 ? null : SDLKeyboard.SDL_GetKeyName(SDLKeyboard.SDL_GetKeyFromScancode(scancode, (short) 0, false));

        return name == null || name.isEmpty() ? null : name;
    }

    /** @return whether the game holds the cursor, as it does to look around */
    public static boolean isCursorHeld(long window)
    {
        return SDLMouse.SDL_GetWindowRelativeMouseMode(window);
    }

    public static boolean matches(KeyMapping binding, int key, int scanCode)
    {
        return binding.matches(event(key));
    }

    public static InputConstants.Key of(int key, int scanCode)
    {
        return InputConstants.getKey(event(key));
    }

    private static KeyEvent event(int key)
    {
        return new KeyEvent(SdlInput.toScancode(key), 0, 0, false);
    }
}
