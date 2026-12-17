package mchorse.bbs_mod.graphics.texture;

import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.resources.Identifier;

import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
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
    private static final Map<Integer, WeakViewRef> VIEW_HANDLES = new ConcurrentHashMap<>();
    private static final ReferenceQueue<TextureHandle> VIEW_QUEUE = new ReferenceQueue<>();
    private static final Map<Integer, Identifier> HANDLE_IDENTIFIERS = new ConcurrentHashMap<>();
    private static final Map<TextureHandle, Integer> HANDLE_IDS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<GpuTextureView, ViewEntry> VIEW_ENTRIES = Collections.synchronizedMap(new WeakHashMap<>());

    private record ViewEntry(int id, TextureHandle handle)
    {}

    private static final class WeakViewRef extends WeakReference<TextureHandle>
    {
        private final int id;

        private WeakViewRef(int id, TextureHandle referent, ReferenceQueue<TextureHandle> queue)
        {
            super(referent, queue);
            this.id = id;
        }
    }

    private static final class ViewTextureHandle implements TextureHandle
    {
        private final WeakReference<GpuTextureView> view;
        private final GpuSampler sampler;

        private ViewTextureHandle(GpuTextureView view, GpuSampler sampler)
        {
            this.view = new WeakReference<>(view);
            this.sampler = sampler;
        }

        @Override
        public GpuTextureView textureView()
        {
            return this.view.get();
        }

        @Override
        public GpuSampler sampler()
        {
            return this.sampler;
        }
    }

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

        if (identifier == null)
        {
            GpuTextureView view = handle.textureView();

            if (view != null && !view.isClosed())
            {
                return idForView(view, handle.sampler());
            }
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

    /** Returns a stable synthetic ID for a raw {@link GpuTextureView} without strongly pinning it. */
    public static int idForView(GpuTextureView view, GpuSampler sampler)
    {
        if (view == null || view.isClosed())
        {
            return 0;
        }

        purgeStaleViews();

        synchronized (VIEW_ENTRIES)
        {
            ViewEntry existing = VIEW_ENTRIES.get(view);

            if (existing != null)
            {
                return existing.id();
            }

            int id = allocateSyntheticId();
            TextureHandle handle = new ViewTextureHandle(view, sampler);

            VIEW_ENTRIES.put(view, new ViewEntry(id, handle));
            VIEW_HANDLES.put(id, new WeakViewRef(id, handle, VIEW_QUEUE));

            return id;
        }
    }

    private static void purgeStaleViews()
    {
        Reference<? extends TextureHandle> ref;

        while ((ref = VIEW_QUEUE.poll()) != null)
        {
            if (ref instanceof WeakViewRef weakRef)
            {
                VIEW_HANDLES.remove(weakRef.id, weakRef);
            }
        }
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

        if (texture != null)
        {
            return texture;
        }

        TextureHandle strong = HANDLES.get(id);

        if (strong != null)
        {
            return strong;
        }

        WeakViewRef weak = VIEW_HANDLES.get(id);

        if (weak == null)
        {
            return null;
        }

        TextureHandle handle = weak.get();

        if (handle == null)
        {
            VIEW_HANDLES.remove(id, weak);
        }

        return handle;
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

        TextureHandle handle = getHandle(id);
        GpuTextureView view = handle == null ? null : handle.textureView();

        return view == null ? null : view.texture();
    }

    public static GpuTextureView resolveView(int id)
    {
        TextureHandle handle = getHandle(id);

        return handle == null ? null : handle.textureView();
    }
}
