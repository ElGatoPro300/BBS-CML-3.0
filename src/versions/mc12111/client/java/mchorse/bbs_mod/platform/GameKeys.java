package mchorse.bbs_mod.platform;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;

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

    public static boolean matches(KeyMapping binding, int key, int scanCode)
    {
        return binding.matches(new KeyEvent(key, scanCode, 0));
    }

    public static InputConstants.Key of(int key, int scanCode)
    {
        return InputConstants.getKey(new KeyEvent(key, scanCode, 0));
    }
}
