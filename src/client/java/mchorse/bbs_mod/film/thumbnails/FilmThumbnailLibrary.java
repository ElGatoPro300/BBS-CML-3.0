package mchorse.bbs_mod.film.thumbnails;

import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Bounded texture cache owned and disposed by the application's texture manager. */
public final class FilmThumbnailLibrary
{
    private final Map<String, Entry> entries = new LinkedHashMap<>(16, 0.75F, true);

    private static Texture upload(FilmThumbnailCodec.ImageData image)
    {
        boolean openGl = GlState.isOpenGl();
        int alignment = openGl ? GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT) : 4;
        int rowLength = openGl ? GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH) : 0;
        int skipPixels = openGl ? GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS) : 0;
        int skipRows = openGl ? GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS) : 0;
        try (RenderPassState state = new RenderPassState())
        {
            ByteBuffer bytes = MemoryUtil.memAlloc(image.rgba().length);
            bytes.put(image.rgba()).flip();
            Texture texture = new Texture();
            texture.setFilter(GL11.GL_LINEAR);
            texture.uploadTexture(new Pixels(bytes, image.width(), image.height()));
            return texture;
        }
        finally
        {
            if (openGl)
            {
                GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, alignment);
                GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, rowLength);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, skipPixels);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, skipRows);
            }
        }
    }

    public Texture get(String encoded)
    {
        if (encoded == null || encoded.isEmpty() || encoded.length() > FilmThumbnailCodec.MAX_ENCODED_LENGTH)
        {
            return null;
        }
        Entry entry = this.entries.get(encoded);
        if (entry == null)
        {
            entry = new Entry();
            this.entries.put(encoded, entry);
            Entry pending = entry;
            CompletableFuture.supplyAsync(() ->
            {
                try
                {
                    return FilmThumbnailCodec.decode(encoded);
                }
                catch (Exception exception)
                {
                    return null;
                }
            }, Util.ioPool()).thenAccept(image -> Minecraft.getInstance().execute(() ->
            {
                if (image != null && this.entries.get(encoded) == pending)
                {
                    pending.texture = upload(image);
                }
            }));
            while (this.entries.size() > 64)
            {
                String oldest = this.entries.keySet().iterator().next();
                Entry removed = this.entries.remove(oldest);
                if (removed.texture != null)
                {
                    removed.texture.delete();
                }
            }
        }
        return entry.texture;
    }

    public void clear()
    {
        for (Entry entry : this.entries.values())
        {
            if (entry.texture != null)
            {
                entry.texture.delete();
            }
        }
        this.entries.clear();
    }

    private static final class Entry
    {
        private Texture texture;
    }
}
