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

/** The textures the programs read, by the numbers the mod gives them: the graphics card has none in this version. */
public final class TextureBinds
{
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

    /** @return the one of the blocks */
    public static TextureAtlas blocks()
    {
        return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(TextureAtlas.LOCATION_BLOCKS);
    }

    public static boolean isAtlas(Identifier atlas, int texture)
    {
        return ShaderDrawScope.getTextureGlId(atlas) == texture;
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
