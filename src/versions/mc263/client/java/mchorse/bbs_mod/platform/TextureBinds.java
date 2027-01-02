package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.DrawLook;
import mchorse.bbs_mod.graphics.ShaderDrawScope;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Textures bound in their units. Here the unit and the texture a program reads are the same thing. */
public final class TextureBinds
{
    /** The atlas that the items with a picture of their own are drawn from. */
    public static final Identifier ITEMS = TextureAtlas.LOCATION_ITEMS;

    private TextureBinds()
    {}

    /** @param unit with {@code GL_TEXTURE0} added */
    public static void unit(int unit)
    {
        GlStateManager._activeTexture(unit);
    }

    public static void bind(int target, int texture)
    {
        GlStateManager._bindTexture(texture);
    }

    /** Binds a texture for the programs to read in a unit. */
    public static void use(int unit, int texture)
    {
        DrawLook.setTexture(unit, texture);

        if (unit == 0)
        {
            BBSRendering.syncIrisAlbedo(texture);
        }
    }

    /** @return the texture, or 0 when it was deleted */
    public static int alive(int texture)
    {
        return texture == 0 || GL11.glIsTexture(texture) ? texture : 0;
    }

    /** Called before the first bind of a texture that was just made. */
    public static void forget()
    {
        /* The game still has the id of a deleted one as bound, and the card gives the ids again */
        GlStateManager._bindTexture(0);
    }

    /** Called when the smaller copies of a texture are made, and when its picture is put without them. */
    public static void levels(int target, boolean mipmap)
    {
        /* The samplers of the game read black from a level that is not there */
        GL11.glTexParameteri(target, GL30.GL_TEXTURE_MAX_LEVEL, mipmap ? 1000 : 0);
    }

    /** Leaves the texture the programs read in the first unit as the one that is bound. */
    public static void chosen()
    {
        GlStateManager._activeTexture(GL30.GL_TEXTURE0);
    }

    public static void none()
    {
        GlStateManager._activeTexture(GL30.GL_TEXTURE0);
        GlStateManager._bindTexture(0);
    }

    /** The one of the graphics card. */
    public static int idOf(Identifier texture)
    {
        return ShaderDrawScope.getTextureGlId(texture);
    }

    public static int idOf(AbstractTexture texture)
    {
        return texture == null || texture.getTexture() == null ? -1 : ShaderDrawScope.getTextureGlId(texture);
    }

    /** The one a layer draws with. */
    public static int ofLayer(RenderType layer)
    {
        return ShaderDrawScope.getLayerTextureId(layer);
    }

    /** @return an atlas, or {@code null} while there is none */
    public static TextureAtlas atlas(Identifier id)
    {
        return Minecraft.getInstance().getTextureManager().getTexture(id) instanceof TextureAtlas atlas ? atlas : null;
    }

    public static boolean isAtlas(Identifier atlas, int texture)
    {
        return ShaderDrawScope.getTextureGlId(atlas) == texture;
    }

    public static DynamicTexture picture(String label, NativeImage image)
    {
        return new DynamicTexture(() -> label, image);
    }

    public static int create()
    {
        return GlStateManager._genTexture();
    }

    public static void delete(int texture)
    {
        GlStateManager._deleteTexture(texture);
    }
}
