package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.graphics.texture.Texture;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;

import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Framebuffers handed out by size and taken back after the draw. Forms that render into a
 * framebuffer of their own ask here instead of keeping one each, so a hundred of them cost
 * as many buffers as there are sizes on screen at once, not a hundred.
 */
public class FramebufferPool
{
    private static final int MAX_IDLE_BUFFERS = 8;
    private static final long MAX_IDLE_BYTES = 128L * 1024L * 1024L;

    private final Set<Framebuffer> idle = new LinkedHashSet<>();
    private final Set<Framebuffer> active = new HashSet<>();
    private final boolean depth;
    private long idleBytes;

    public FramebufferPool()
    {
        this(true);
    }

    public FramebufferPool(boolean depth)
    {
        this.depth = depth;
    }

    private long getBytes(Framebuffer framebuffer)
    {
        Texture texture = framebuffer.getMainTexture();

        long pixels = (long) texture.width * texture.height;

        /* Include a full mip chain conservatively once the texture has allocated one. */
        return pixels * ((texture.isMipmap() ? 8L : 4L) * framebuffer.textures.size() + (this.depth ? 4L : 0L));
    }

    private Framebuffer create(int width, int height)
    {
        Framebuffer previousFb = Framebuffer.current();
        RenderTarget previousMc = Framebuffer.currentMinecraft();
        Framebuffer framebuffer = new Framebuffer();

        try
        {
            Texture texture = new Texture();

            texture.setSize(width, height);
            texture.setFilter(FilterMode.NEAREST);
            texture.setWrap(AddressMode.CLAMP_TO_EDGE);
            texture.setMaxMipLevel(0);

            framebuffer.deleteTextures().attach(texture);

            if (this.depth)
            {
                Renderbuffer renderbuffer = new Renderbuffer();

                renderbuffer.resize(width, height);
                framebuffer.attach(renderbuffer);
            }

            return framebuffer;
        }
        catch (RuntimeException | Error e)
        {
            framebuffer.delete();

            throw e;
        }
        finally
        {
            Framebuffer.restoreBinding(previousFb, previousMc);
        }
    }

    public Framebuffer get(int width, int height)
    {
        Iterator<Framebuffer> iterator = this.idle.iterator();

        while (iterator.hasNext())
        {
            Framebuffer framebuffer = iterator.next();
            Texture texture = framebuffer.getMainTexture();

            if (texture.width == width && texture.height == height)
            {
                iterator.remove();
                this.idleBytes -= this.getBytes(framebuffer);
                this.active.add(framebuffer);

                return framebuffer;
            }
        }

        Framebuffer framebuffer = this.create(width, height);

        this.active.add(framebuffer);

        return framebuffer;
    }

    public void release(Framebuffer framebuffer)
    {
        if (!this.active.remove(framebuffer))
        {
            return;
        }

        this.idle.add(framebuffer);
        this.idleBytes += this.getBytes(framebuffer);

        Iterator<Framebuffer> iterator = this.idle.iterator();

        while (this.idle.size() > MAX_IDLE_BUFFERS || this.idleBytes > MAX_IDLE_BYTES)
        {
            Framebuffer oldest = iterator.next();

            iterator.remove();
            this.idleBytes -= this.getBytes(oldest);
            oldest.delete();
        }
    }

    public void delete()
    {
        for (Framebuffer framebuffer : this.idle)
        {
            framebuffer.delete();
        }

        for (Framebuffer framebuffer : this.active)
        {
            framebuffer.delete();
        }

        this.idle.clear();
        this.active.clear();
        this.idleBytes = 0L;
    }
}
