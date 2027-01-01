package mchorse.bbs_mod.platform;

import com.mojang.blaze3d.platform.GlStateManager;

import org.lwjgl.opengl.GL11;

/** How the textures of BBS are bound. */
public final class TextureBinds
{
    private TextureBinds()
    {}

    public static void unit(int unit)
    {
        GlStateManager.glActiveTexture(unit);
    }

    public static void bind(int target, int texture)
    {
        GL11.glBindTexture(target, texture);
    }

    /** Binds to the first unit the texture that was chosen for the next draw. The game does it by itself when it binds the program. */
    public static void chosen()
    {}

    /** Leaves the first unit with no texture, after the layers of the game. */
    public static void none()
    {}
}
