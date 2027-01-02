package mchorse.bbs_mod.film.thumbnails;

import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.utils.resources.Pixels;

import java.nio.ByteBuffer;

/** Reads only a reduced scene texture, preserving the caller's framebuffer and pixel state. */
public final class FilmThumbnailCapture
{
    public static FilmThumbnailCodec.ImageData read(Texture source)
    {
        return read(source, FilmThumbnailCodec.MAX_EDGE);
    }

    /** @param maxEdge the longest side of the result; a smaller source keeps its size */
    public static FilmThumbnailCodec.ImageData read(Texture source, int maxEdge)
    {
        if (source == null || source.width < 1 || source.height < 1)
        {
            throw new IllegalArgumentException("Scene texture is unavailable");
        }
        float scale = Math.min(1F, maxEdge / (float) Math.max(source.width, source.height));
        int width = Math.max(1, Math.round(source.width * scale));
        int height = Math.max(1, Math.round(source.height * scale));
        return readRenderPearl(source, width, height);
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
