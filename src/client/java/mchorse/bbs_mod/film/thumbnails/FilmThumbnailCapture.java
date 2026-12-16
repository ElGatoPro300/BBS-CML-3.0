package mchorse.bbs_mod.film.thumbnails;

import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.utils.resources.Pixels;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;

/** Reads only a reduced scene texture, preserving the caller's framebuffer and pixel state. */
public final class FilmThumbnailCapture
{
    public static FilmThumbnailCodec.ImageData read(Texture source)
    {
        if (source == null || source.width < 1 || source.height < 1)
        {
            throw new IllegalArgumentException("Scene texture is unavailable");
        }
        float scale = Math.min(1F, FilmThumbnailCodec.MAX_EDGE / (float) Math.max(source.width, source.height));
        int width = Math.max(1, Math.round(source.width * scale));
        int height = Math.max(1, Math.round(source.height * scale));
        if (!GlState.isOpenGl())
        {
            return readRenderPearl(source, width, height);
        }
        int packBuffer = GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
        int alignment = GL11.glGetInteger(GL11.GL_PACK_ALIGNMENT);
        int rowLength = GL11.glGetInteger(GL11.GL_PACK_ROW_LENGTH);
        int skipPixels = GL11.glGetInteger(GL11.GL_PACK_SKIP_PIXELS);
        int skipRows = GL11.glGetInteger(GL11.GL_PACK_SKIP_ROWS);
        Framebuffer read = null;
        Framebuffer write = null;
        try (RenderPassState state = new RenderPassState())
        {
            read = new Framebuffer().attach(source, GL30.GL_COLOR_ATTACHMENT0);
            Texture reduced = OffscreenTextures.create(width, height, TextureFormat.RGBA_U8, GL11.GL_LINEAR);
            write = new Framebuffer().deleteTextures().attach(reduced, GL30.GL_COLOR_ATTACHMENT0);
            OffscreenTextures.check();
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glDisable(GL30.GL_FRAMEBUFFER_SRGB);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read.id);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, write.id);
            GL30.glBlitFramebuffer(0, 0, source.width, source.height, 0, 0, width, height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, write.id);
            GL30.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
            GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, 0);
            GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS, 0);
            GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS, 0);
            ByteBuffer pixels = BufferUtils.createByteBuffer(width * height * 4);
            GL11.glReadPixels(0, 0, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            byte[] bytes = new byte[pixels.remaining()];
            pixels.get(bytes);
            return new FilmThumbnailCodec.ImageData(width, height, bytes);
        }
        finally
        {
            if (read != null)
            {
                read.delete();
            }
            if (write != null)
            {
                write.delete();
            }
            GL30.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, packBuffer);
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, alignment);
            GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, rowLength);
            GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS, skipPixels);
            GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS, skipRows);
        }
    }

    private static FilmThumbnailCodec.ImageData readRenderPearl(Texture source, int width, int height)
    {
        Pixels pixels = Texture.pixelsFromTexture(source);

        if (pixels == null)
        {
            throw new IllegalArgumentException("Scene texture readback failed");
        }

        try
        {
            ByteBuffer src = pixels.getBuffer();
            int srcW = pixels.width;
            int srcH = pixels.height;
            byte[] out = new byte[width * height * 4];

            for (int y = 0; y < height; y++)
            {
                int sy = Math.min(srcH - 1, (int) ((y + 0.5F) * srcH / height));

                for (int x = 0; x < width; x++)
                {
                    int sx = Math.min(srcW - 1, (int) ((x + 0.5F) * srcW / width));
                    int srcOffset = (sy * srcW + sx) * 4;
                    int dstOffset = (y * width + x) * 4;

                    out[dstOffset] = src.get(srcOffset);
                    out[dstOffset + 1] = src.get(srcOffset + 1);
                    out[dstOffset + 2] = src.get(srcOffset + 2);
                    out[dstOffset + 3] = src.get(srcOffset + 3);
                }
            }

            return new FilmThumbnailCodec.ImageData(width, height, out);
        }
        finally
        {
            pixels.delete();
        }
    }

    private FilmThumbnailCapture()
    {}
}
