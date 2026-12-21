package mchorse.bbs_mod.graphics.texture;

import mchorse.bbs_mod.BBSMod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.resources.Identifier;

import com.mojang.renderpearl.api.textures.GpuTextureView;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Bridges BBS {@link Texture} instances (backed by RenderPearl {@link com.mojang.renderpearl.api.textures.GpuTexture})
 * into Minecraft's {@code TextureManager} so {@code GuiGraphicsExtractor} can sample them.
 */
public final class AdoptedTexture
{
    private static final Map<Texture, Identifier> REGISTRY = new WeakHashMap<>();
    private static int counter;

    private AdoptedTexture()
    {}

    public static GpuTextureView view(Texture texture)
    {
        if (texture == null || !texture.isValid())
        {
            return null;
        }

        return texture.textureView();
    }

    public static Identifier identifier(Texture texture)
    {
        if (texture == null || !texture.isValid())
        {
            return null;
        }

        Identifier id = REGISTRY.get(texture);

        if (id != null)
        {
            return id;
        }

        id = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "adopted/" + (counter++));
        Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(texture, (loc, path) -> {}));
        REGISTRY.put(texture, id);

        return id;
    }

    public static Identifier identifier(int handleId, int width, int height, boolean linear)
    {
        return identifier(handleId, width, height, linear, false);
    }

    public static Identifier identifier(int handleId, int width, int height, boolean linear, boolean mipmap)
    {
        if (handleId < 0)
        {
            return null;
        }

        Texture registered = GpuTextureRegistry.get(handleId);

        if (registered != null)
        {
            return identifier(registered);
        }

        return GpuTextureRegistry.getIdentifier(handleId);
    }

}
