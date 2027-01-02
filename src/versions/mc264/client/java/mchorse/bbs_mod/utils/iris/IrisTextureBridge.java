package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.mixin.client.iris.TextureTrackerAccessor;

import net.minecraft.client.renderer.texture.TextureHandle;

import net.irisshaders.iris.pbr.TextureTracker;
import net.irisshaders.iris.pbr.texture.PBRTextureManager;

import com.mojang.blaze3d.textures.GpuTexture;

import java.util.HashMap;
import java.util.Map;

/**
 * Bridges BBS texture ids to Iris 1.12's {@link GpuTexture}-keyed
 * {@link TextureTracker} and {@link PBRTextureManager}, keeping strong references
 * so tracked wrappers are not evicted from Iris's weak maps.
 */
public final class IrisTextureBridge
{
    private static final Map<Integer, IrisRawTexture> WRAPPERS = new HashMap<>();
    private static final Map<Integer, TextureHandle> BORROWED_VIEWS = new HashMap<>();

    private IrisTextureBridge()
    {}

    public static void track(int glId, IrisRawTexture wrapper)
    {
        if (glId <= 0 || wrapper == null)
        {
            return;
        }

        WRAPPERS.put(glId, wrapper);

        GpuTexture texture = wrapper.resolveTexture();

        if (texture != null)
        {
            TextureTracker.INSTANCE.trackTexture(texture, wrapper);
        }
    }

    public static void invalidatePbr(int glId)
    {
        GpuTexture texture = resolveGpuTexture(glId);

        if (texture != null)
        {
            PBRTextureManager.INSTANCE.onDeleteTexture(texture);
        }
    }

    public static void untrack(int glId)
    {
        if (glId <= 0)
        {
            return;
        }

        IrisRawTexture previous = WRAPPERS.remove(glId);
        TextureHandle borrowed = BORROWED_VIEWS.remove(glId);

        if (borrowed != null && borrowed instanceof AutoCloseable closeable)
        {
            try
            {
                closeable.close();
            }
            catch (Exception ignored)
            {
            }
        }

        GpuTexture texture = previous != null ? previous.resolveTexture() : findTrackedGpuTexture(glId);

        if (texture != null)
        {
            PBRTextureManager.INSTANCE.onDeleteTexture(texture);
            TextureTracker.INSTANCE.onDeleteTexture(texture);
        }

        TextureTracker.INSTANCE.onDeleteTexture(glId);
    }

    public static void clear()
    {
        WRAPPERS.clear();
        BORROWED_VIEWS.clear();
    }

    public static GpuTexture resolveGpuTexture(int glId)
    {
        if (glId <= 0)
        {
            return null;
        }

        IrisRawTexture wrapper = WRAPPERS.get(glId);

        if (wrapper != null)
        {
            GpuTexture texture = wrapper.resolveTexture();

            if (texture != null)
            {
                return texture;
            }
        }

        GpuTexture registered = GpuTextureRegistry.resolveTexture(glId);

        if (registered != null)
        {
            return registered;
        }

        return findTrackedGpuTexture(glId);
    }

    private static GpuTexture findTrackedGpuTexture(int glId)
    {
        Map<GpuTexture, TextureHandle> textures = ((TextureTrackerAccessor) (Object) TextureTracker.INSTANCE).bbs$getTextures();

        for (GpuTexture texture : textures.keySet())
        {
        }

        return null;
    }
}
