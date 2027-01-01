package mchorse.bbs_mod.platform;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL30;

/** How the textures of BBS are bound: the game remembers what it bound, and does not bind it again. */
public final class TextureBinds
{
    private TextureBinds()
    {}

    public static void unit(int unit)
    {
        GlStateManager._activeTexture(unit);
    }

    public static void bind(int target, int texture)
    {
        GlStateManager._bindTexture(texture);
    }

    /** Binds to the first unit the texture that was chosen for the next draw. */
    public static void chosen()
    {
        GlStateManager._activeTexture(GL30.GL_TEXTURE0);
        GlStateManager._bindTexture(RenderSystem.getShaderTexture(0));
    }

    /** Leaves the first unit with no texture, after the layers of the game. */
    public static void none()
    {
        GlStateManager._activeTexture(GL30.GL_TEXTURE0);
        GlStateManager._bindTexture(0);
        RenderSystem.setShaderTexture(0, 0);
    }
}
