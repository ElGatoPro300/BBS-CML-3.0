package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.minecraft.util.Util;

import com.mojang.renderpearl.api.textures.FilterMode;

import java.io.InputStream;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Bounded browser-owned thumbnails; decoding never runs on the rendering thread. */
public final class TextureBrowserImages
{
    private final Map<Link, Entry> entries = new LinkedHashMap<>(16, 0.75F, true);
    private int requests;

    public static Pixels decode(Link link)
    {
        try (InputStream stream = BBSMod.getProvider().getAsset(link))
        {
            Pixels source = Pixels.fromPNGStream(stream);

            if (source.width <= 160 && source.height <= 160)
            {
                return source;
            }

            try
            {
                float scale = Math.min(160F / source.width, 160F / source.height);
                Pixels small = Pixels.fromSize(Math.max(1, Math.round(source.width * scale)), Math.max(1, Math.round(source.height * scale)));
                small.drawPixels(source, 0, 0, small.width, small.height, 0, 0, source.width, source.height);
                small.rewindBuffer();
                return small;
            }
            finally
            {
                source.delete();
            }
        }
        catch (Exception exception)
        {
            return null;
        }
    }

    public void beginFrame()
    {
        this.requests = 0;
        int uploads = 0;

        for (Entry entry : this.entries.values())
        {
            if (entry.pending != null && entry.pending.isDone() && uploads < 2)
            {
                Pixels pixels = entry.pending.join();
                entry.pending = null;

                if (pixels != null)
                {
                    try (RenderPassState state = new RenderPassState())
                    {
                        entry.texture = Texture.textureFromPixels(pixels, FilterMode.NEAREST);
                    }

                    uploads++;
                }
            }
        }
    }

    public Texture get(Link link)
    {
        Entry entry = this.entries.get(link);

        if (entry == null)
        {
            long pending = this.entries.values().stream().filter(value -> value.pending != null).count();

            if (this.requests >= 2 || pending >= 8)
            {
                return null;
            }

            this.requests++;
            entry = new Entry();
            entry.pending = CompletableFuture.supplyAsync(() -> decode(link), Util.ioPool());
            this.entries.put(link, entry);

            while (this.entries.size() > 128)
            {
                Iterator<Entry> oldest = this.entries.values().iterator();
                this.dispose(oldest.next());
                oldest.remove();
            }
        }

        return entry.texture;
    }

    private void dispose(Entry entry)
    {
        if (entry.texture != null)
        {
            entry.texture.delete();
        }

        if (entry.pending != null)
        {
            entry.pending.thenAccept(pixels ->
            {
                if (pixels != null)
                {
                    pixels.delete();
                }
            });
        }
    }

    public void clear()
    {
        for (Entry entry : this.entries.values())
        {
            this.dispose(entry);
        }

        this.entries.clear();
    }

    private static final class Entry
    {
        private CompletableFuture<Pixels> pending;
        private Texture texture;
    }
}
