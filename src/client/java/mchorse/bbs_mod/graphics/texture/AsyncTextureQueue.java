package mchorse.bbs_mod.graphics.texture;

import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.resources.Pixels;

import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Offloads PNG disk reads and STB decoding onto a bounded low-priority pool and
 * paces OpenGL texture uploads to at most one per frame to prevent render hitches.
 */
final class AsyncTextureQueue
{
    private static final long MIN_UPLOAD_INTERVAL_NS = 12_000_000L;
    private static final int WORKER_THREADS = 1;

    private static final AtomicInteger THREAD_ID = new AtomicInteger();
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(WORKER_THREADS, (runnable) ->
    {
        Thread thread = new Thread(runnable, "BBS-Async-Texture-" + THREAD_ID.incrementAndGet());

        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY + 1);

        return thread;
    });

    private final Object lock = new Object();
    private final Set<Link> pending = new HashSet<>();
    private final Map<Link, Pixels> ready = new HashMap<>();
    private final Set<Link> failed = new HashSet<>();

    private int generation;
    private long lastUploadNanos;

    public Texture pollOrRequest(Link link, int filter, TextureManager manager)
    {
        Pixels pixels = null;
        boolean shouldSchedule = false;
        int requestGen;

        synchronized (this.lock)
        {
            if (this.failed.contains(link))
            {
                return null;
            }

            pixels = this.ready.get(link);

            if (pixels != null)
            {
                long now = System.nanoTime();

                if (now - this.lastUploadNanos < MIN_UPLOAD_INTERVAL_NS)
                {
                    return null;
                }

                this.ready.remove(link);
                this.lastUploadNanos = now;
            }
            else if (!this.pending.contains(link))
            {
                this.pending.add(link);
                shouldSchedule = true;
            }

            requestGen = this.generation;
        }

        if (pixels != null)
        {
            return uploadTexture(link, filter, pixels, manager);
        }

        if (shouldSchedule)
        {
            EXECUTOR.execute(() -> this.decodeOffThread(link, requestGen, manager));
        }

        return null;
    }

    public void prewarm(Link link, TextureManager manager)
    {
        if (link == null)
        {
            return;
        }

        boolean shouldSchedule = false;
        int requestGen;

        synchronized (this.lock)
        {
            if (!this.pending.contains(link) && !this.ready.containsKey(link) && !this.failed.contains(link))
            {
                this.pending.add(link);
                shouldSchedule = true;
            }

            requestGen = this.generation;
        }

        if (shouldSchedule)
        {
            EXECUTOR.execute(() -> this.decodeOffThread(link, requestGen, manager));
        }
    }

    public void uploadOneReady(TextureManager manager)
    {
        Link link = null;
        Pixels pixels = null;

        synchronized (this.lock)
        {
            if (this.ready.isEmpty())
            {
                return;
            }

            long now = System.nanoTime();

            if (now - this.lastUploadNanos < MIN_UPLOAD_INTERVAL_NS)
            {
                return;
            }

            Map.Entry<Link, Pixels> first = this.ready.entrySet().iterator().next();

            link = first.getKey();
            pixels = first.getValue();
            this.ready.remove(link);
            this.lastUploadNanos = now;
        }

        if (link != null && pixels != null)
        {
            if (manager.textures.containsKey(link) || manager.animatedTextures.containsKey(link))
            {
                pixels.delete();
            }
            else
            {
                uploadTexture(link, GL11.GL_NEAREST, pixels, manager);
            }
        }
    }

    public boolean isFailed(Link link)
    {
        synchronized (this.lock)
        {
            return this.failed.contains(link);
        }
    }

    private void decodeOffThread(Link link, int requestGen, TextureManager manager)
    {
        Pixels pixels = null;

        try
        {
            pixels = manager.getPixels(link);
        }
        catch (Exception ignored)
        {
            pixels = null;
        }

        boolean discard = false;

        synchronized (this.lock)
        {
            this.pending.remove(link);

            if (requestGen != this.generation)
            {
                discard = true;
            }
            else if (pixels != null)
            {
                Pixels previous = this.ready.put(link, pixels);

                if (previous != null)
                {
                    previous.delete();
                }
            }
            else
            {
                this.failed.add(link);
            }
        }

        if (discard && pixels != null)
        {
            pixels.delete();
        }
    }

    private static Texture uploadTexture(Link link, int filter, Pixels pixels, TextureManager manager)
    {
        if (!GlState.isOpenGl())
        {
            Texture texture = Texture.textureFromPixels(pixels, filter);

            manager.textures.put(link, texture);

            return texture;
        }

        int previousBinding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int alignment = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
        int rowLength = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
        int skipPixels = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
        int skipRows = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);

        try
        {
            Texture texture = Texture.textureFromPixels(pixels, filter);

            manager.textures.put(link, texture);

            return texture;
        }
        finally
        {
            GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, alignment);
            GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, rowLength);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, skipPixels);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, skipRows);
            GlState._bindTexture(previousBinding == 0 || GL11.glIsTexture(previousBinding) ? previousBinding : 0);
        }
    }

    public void invalidate(Link link)
    {
        Pixels removed;

        synchronized (this.lock)
        {
            this.pending.remove(link);
            this.failed.remove(link);
            removed = this.ready.remove(link);
        }

        if (removed != null)
        {
            removed.delete();
        }
    }

    public void clear()
    {
        Map<Link, Pixels> leftover;

        synchronized (this.lock)
        {
            this.generation++;
            this.pending.clear();
            this.failed.clear();
            leftover = new HashMap<>(this.ready);
            this.ready.clear();
        }

        for (Pixels pixels : leftover.values())
        {
            pixels.delete();
        }
    }

    public boolean isPending(Link link)
    {
        synchronized (this.lock)
        {
            return this.pending.contains(link) || this.ready.containsKey(link);
        }
    }

    public int getPendingCount()
    {
        synchronized (this.lock)
        {
            return this.pending.size() + this.ready.size();
        }
    }
}
