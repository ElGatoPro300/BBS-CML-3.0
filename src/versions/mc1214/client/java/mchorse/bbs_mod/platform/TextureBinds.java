package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.graphics.DrawLook;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** How the textures of BBS are bound: the game remembers what it bound, and does not bind it again. */
public final class TextureBinds
{
    /** The atlas that the items with a picture of their own are drawn from: here, the one of the blocks. */
    public static final Identifier ITEMS = TextureAtlas.LOCATION_BLOCKS;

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
    /** Binds a texture for the programs to read in a unit. */
    public static void use(int unit, int texture)
    {
        DrawLook.setTexture(unit, texture);
    }

    /** @return the texture, or 0 when it was deleted */
    public static int alive(int texture)
    {
        return texture == 0 || GL11.glIsTexture(texture) ? texture : 0;
    }

    /** Called before the first bind of a texture that was just made. */
    public static void forget()
    {}

    /** Called when the smaller copies of a texture are made, and when its picture is put without them. */
    public static void levels(int target, boolean mipmap)
    {}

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

    /** The one of the graphics card. */
    public static int idOf(Identifier texture)
    {
        return idOf(Minecraft.getInstance().getTextureManager().getTexture(texture));
    }

    public static int idOf(AbstractTexture texture)
    {
        return texture == null ? -1 : texture.getId();
    }

    /** The one a layer draws with. */
    public static int ofLayer(RenderType layer)
    {
        layer.setupRenderState();

        try
        {
            return RenderSystem.getShaderTexture(0);
        }
        finally
        {
            layer.clearRenderState();
        }
    }

    /** @return an atlas, or {@code null} while there is none */
    public static TextureAtlas atlas(Identifier id)
    {
        return Minecraft.getInstance().getTextureManager().getTexture(id) instanceof TextureAtlas atlas ? atlas : null;
    }

    public static boolean isAtlas(Identifier atlas, int texture)
    {
        TextureAtlas found = Minecraft.getInstance().getModelManager().getAtlas(atlas);

        return found != null && found.getId() == texture;
    }

    public static DynamicTexture picture(String label, NativeImage image)
    {
        return new DynamicTexture(image);
    }

    public static int create()
    {
        return TextureUtil.generateTextureId();
    }

    public static void delete(int texture)
    {
        TextureUtil.releaseTextureId(texture);
    }
}
