package mchorse.bbs_mod.graphics.texture;

import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.resources.Identifier;

import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Maps BBS and vanilla texture integer handles to their RenderPearl {@link Texture} or {@link TextureHandle} instances.
 * On OpenGL the handle is the real GL texture ID; on Vulkan it is a synthetic positive handle.
 */
public final class GpuTextureRegistry
{
    private static final AtomicInteger NEXT_SYNTHETIC_ID = new AtomicInteger(1_000_000);
    private static final Map<Integer, Texture> TEXTURES = new ConcurrentHashMap<>();
    private static final Map<Integer, TextureHandle> HANDLES = new ConcurrentHashMap<>();
    private static final Map<Integer, Identifier> HANDLE_IDENTIFIERS = new ConcurrentHashMap<>();
    private static final Map<TextureHandle, Integer> HANDLE_IDS = Collections.synchronizedMap(new WeakHashMap<>());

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

    public static int idFor(TextureHandle handle)
    {
        return idFor(handle, null);
    }

    public static int idFor(TextureHandle handle, Identifier identifier)
    {
        if (handle == null)
        {
            return 0;
        }

        if (handle instanceof Texture texture)
        {
            return texture.id;
        }

        Integer existing = HANDLE_IDS.get(handle);

        if (existing != null)
        {
            if (identifier != null)
            {
                HANDLE_IDENTIFIERS.putIfAbsent(existing, identifier);
            }

            return existing;
        }

        int id = allocateSyntheticId();

        HANDLE_IDS.put(handle, id);
        HANDLES.put(id, handle);

        if (identifier != null)
        {
            HANDLE_IDENTIFIERS.put(id, identifier);
        }

        return id;
    }

    public static Texture get(int id)
    {
        return id > 0 ? TEXTURES.get(id) : null;
    }

    public static TextureHandle getHandle(int id)
    {
        if (id <= 0)
        {
            return null;
        }

        Texture texture = TEXTURES.get(id);

        return texture != null ? texture : HANDLES.get(id);
    }

    public static Identifier getIdentifier(int id)
    {
        return id > 0 ? HANDLE_IDENTIFIERS.get(id) : null;
    }

    public static GpuTexture resolveTexture(int id)
    {
        Texture texture = get(id);

        if (texture != null)
        {
            return texture.getGpuTexture();
        }

        TextureHandle handle = HANDLES.get(id);
        GpuTextureView view = handle == null ? null : handle.textureView();

        return view == null ? null : view.texture();
    }

    public static GpuTextureView resolveView(int id)
    {
        TextureHandle handle = getHandle(id);

        return handle == null ? null : handle.textureView();
    }
}
