package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.graphics.texture.AdoptedTexture;
import mchorse.bbs_mod.mixin.client.iris.TextureTrackerAccessor;

import net.minecraft.client.renderer.texture.AbstractTexture;

import net.irisshaders.iris.pbr.TextureTracker;
import net.irisshaders.iris.pbr.texture.PBRTextureManager;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;

import java.util.HashMap;
import java.util.Map;

/**
 * Bridges BBS OpenGL texture IDs to Iris 1.12's {@link GpuTexture}-keyed
 * {@link TextureTracker} and {@link PBRTextureManager}, keeping strong references
 * so tracked wrappers are not evicted from Iris's weak maps.
 */
public final class IrisTextureBridge
{
    private static final Map<Integer, IrisRawTexture> WRAPPERS = new HashMap<>();
    private static final Map<Integer, AbstractTexture> BORROWED_VIEWS = new HashMap<>();

    private IrisTextureBridge()
    {}

    public static void track(int glId, IrisRawTexture wrapper)
    {
        if (glId <= 0 || wrapper == null)
        {
            return;
        }

        WRAPPERS.put(glId, wrapper);

        GpuTexture texture = wrapper.getTexture();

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
        AbstractTexture borrowed = BORROWED_VIEWS.remove(glId);

        if (borrowed != null)
        {
            borrowed.close();
        }

        GpuTexture texture = previous != null ? previous.getTexture() : findTrackedGpuTexture(glId);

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

        for (AbstractTexture borrowed : BORROWED_VIEWS.values())
        {
            borrowed.close();
        }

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
            GpuTexture texture = wrapper.getTexture();

            if (texture != null)
            {
                return texture;
            }
        }

        return findTrackedGpuTexture(glId);
    }

    public static AbstractTexture getTrackedTexture(int glId)
    {
        if (glId <= 0)
        {
            return null;
        }

        IrisRawTexture wrapper = WRAPPERS.get(glId);

        if (wrapper != null)
        {
            return wrapper;
        }

        GpuTexture texture = findTrackedGpuTexture(glId);

        return texture == null ? null : TextureTracker.INSTANCE.getTexture(texture);
    }

    /** Returns a non-owning {@link GpuTextureView} for any live GL texture ID, tracked or untracked. */
    public static GpuTextureView resolveView(int glId)
    {
        if (glId <= 0)
        {
            return null;
        }

        AbstractTexture tracked = getTrackedTexture(glId);

        if (tracked != null)
        {
            return tracked.getTextureView();
        }

        AbstractTexture borrowed = BORROWED_VIEWS.computeIfAbsent(glId, (id) -> AdoptedTexture.borrow(id, 1, 1));

        return borrowed == null ? null : borrowed.getTextureView();
    }

    private static GpuTexture findTrackedGpuTexture(int glId)
    {
        Map<GpuTexture, AbstractTexture> textures = ((TextureTrackerAccessor) (Object) TextureTracker.INSTANCE).bbs$getTextures();

        for (GpuTexture texture : textures.keySet())
        {
            if (texture instanceof GlTexture gl && gl.glId() == glId)
            {
                return texture;
            }
        }

        return null;
    }
}
