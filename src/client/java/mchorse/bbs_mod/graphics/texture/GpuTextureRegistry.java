package mchorse.bbs_mod.graphics.texture;

import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Maps BBS texture integer handles to their RenderPearl {@link Texture} instances.
 * On OpenGL the handle is the real GL texture ID; on Vulkan it is a synthetic positive handle.
 */
public final class GpuTextureRegistry
{
    private static final AtomicInteger NEXT_SYNTHETIC_ID = new AtomicInteger(1_000_000);
    private static final Map<Integer, Texture> TEXTURES = new ConcurrentHashMap<>();

    private GpuTextureRegistry()
    {}

    public static int allocateSyntheticId()
    {
        return NEXT_SYNTHETIC_ID.getAndIncrement();
    }

    public static void register(int id, Texture texture)
    {
        if (id > 0 && texture != null)
        {
            TEXTURES.put(id, texture);
        }
    }

    public static void unregister(int id, Texture texture)
    {
        if (id > 0)
        {
            TEXTURES.remove(id, texture);
        }
    }

    public static Texture get(int id)
    {
        return id > 0 ? TEXTURES.get(id) : null;
    }

    public static GpuTexture resolveTexture(int id)
    {
        Texture texture = get(id);

        return texture == null ? null : texture.getGpuTexture();
    }

    public static GpuTextureView resolveView(int id)
    {
        Texture texture = get(id);

        return texture == null ? null : texture.textureView();
    }
}
