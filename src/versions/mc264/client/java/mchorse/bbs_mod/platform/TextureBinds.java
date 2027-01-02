package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.graphics.DrawLook;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.graphics.texture.Texture;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.textures.GpuTexture;

/** The textures the programs read, by the numbers the mod gives them: the graphics card has none in this version. */
public final class TextureBinds
{
    /** The atlas that the items with a picture of their own are drawn from. */
    public static final Identifier ITEMS = TextureAtlas.LOCATION_ITEMS;

    private TextureBinds()
    {}

    /** Nothing to do: each texture is given to its place. */
    public static void unit(int unit)
    {}

    /** The one the next draw reads first. */
    public static void bind(int target, int texture)
    {
        DrawLook.setTexture(0, texture);
    }

    /** Binds a texture for the programs to read in a unit. */
    public static void use(int unit, int texture)
    {
        DrawLook.setTexture(unit, texture);
    }

    /** @return the texture, or 0 when it was deleted */
    public static int alive(int texture)
    {
        return GpuTextureRegistry.getHandle(texture) == null ? 0 : texture;
    }

    /** Nothing to do: no texture is left bound. */
    public static void chosen()
    {}

    public static void none()
    {
        DrawLook.setTexture(0, 0);
    }

    public static int idOf(Identifier texture)
    {
        return ShaderDrawScope.getTextureGlId(texture);
    }

    public static int idOf(AbstractTexture texture)
    {
        return texture == null || texture.textureView() == null ? -1 : ShaderDrawScope.getTextureGlId(texture);
    }

    /** The one a layer draws with. */
    public static int ofLayer(RenderType layer)
    {
        return ShaderDrawScope.getLayerTextureId(layer);
    }

    /** @return an atlas, or {@code null} while there is none */
    public static TextureAtlas atlas(Identifier id)
    {
        TextureAtlas[] found = new TextureAtlas[1];

        /* An atlas is not a texture here, and its manager is asked by another name */
        Minecraft.getInstance().getAtlasManager().forEach((name, atlas) ->
        {
            if (atlas.location().equals(id))
            {
                found[0] = atlas;
            }
        });

        return found[0];
    }

    public static boolean isAtlas(Identifier atlas, int texture)
    {
        /* The layers give the number of its picture, which is not the one of the atlas */
        GpuTexture picture = GpuTextureRegistry.resolveTexture(texture);

        return picture != null && picture == GpuTextureRegistry.resolveTexture(ShaderDrawScope.getTextureGlId(atlas));
    }

    public static void delete(int texture)
    {
        Texture own = GpuTextureRegistry.get(texture);

        if (own != null)
        {
            own.delete();
        }
    }
}
