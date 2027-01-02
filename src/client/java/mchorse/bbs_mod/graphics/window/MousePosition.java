package mchorse.bbs_mod.graphics.window;

import mchorse.bbs_mod.mixin.client.MouseAccessor;

import net.minecraft.client.Minecraft;

/** Where the mouse of the game is in its window. */
public final class MousePosition
{
    private MousePosition()
    {}

    public static double x()
    {
        return ((MouseAccessor) Minecraft.getInstance().mouseHandler).bbs$getX();
    }

    public static double y()
    {
        return ((MouseAccessor) Minecraft.getInstance().mouseHandler).bbs$getY();
    }
}
